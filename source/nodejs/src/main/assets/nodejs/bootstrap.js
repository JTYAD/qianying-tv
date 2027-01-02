'use strict'

const http = require('http')
const path = require('path')
const crypto = require('crypto')
const fs = require('fs')
const vm = require('vm')
const Module = require('module')

const [, , indexPath, configPath, dataRoot, bridgePortText, token, runtimePath] = process.argv
const bridgePort = Number(bridgePortText)
const bridgeTokenHeader = 'X-CatVod-Token'
let server = null

process.env.CATVOD_DISABLE_AUTOSTART = '1'
process.env.HOST = '127.0.0.1'
process.env.PORT = '0'
process.env.HOME = dataRoot
process.chdir(dataRoot)

const originalHttpRequest = http.request

function isBridgeRequest(input, options = {}) {
    let host
    let port
    let requestPath
    let method = options.method
    if (typeof input === 'string' || input instanceof URL) {
        const target = new URL(input)
        host = target.hostname
        port = target.port || (target.protocol === 'https:' ? '443' : '80')
        requestPath = target.pathname
    } else if (input && typeof input === 'object') {
        host = input.hostname || input.host
        port = input.port
        requestPath = input.path || input.pathname
        method = input.method
    }
    return String(method || 'GET').toUpperCase() === 'POST'
        && (host === '127.0.0.1' || host === 'localhost')
        && Number(port) === bridgePort
        && String(requestPath || '').split('?', 1)[0] === '/msg'
}

http.request = function authenticatedBridgeRequest(...args) {
    const input = args[0]
    const options = args[1] && typeof args[1] === 'object' ? args[1] : {}
    if (!isBridgeRequest(input, options)) return originalHttpRequest.apply(this, args)
    if (typeof input === 'string' || input instanceof URL) {
        const secured = { ...options, headers: { ...(options.headers || {}), [bridgeTokenHeader]: token } }
        if (args[1] && typeof args[1] === 'object') args[1] = secured
        else args.splice(1, 0, secured)
    } else {
        args[0] = { ...input, headers: { ...(input.headers || {}), [bridgeTokenHeader]: token } }
    }
    return originalHttpRequest.apply(this, args)
}

function send(action, opt = {}) {
    const body = JSON.stringify({ action, opt })
    const request = http.request({
        host: '127.0.0.1',
        port: bridgePort,
        path: '/msg',
        method: 'POST',
        headers: {
            'Content-Type': 'application/json',
            'Content-Length': Buffer.byteLength(body),
            [bridgeTokenHeader]: token,
        },
        timeout: 3000,
    })
    request.on('error', () => {})
    request.on('timeout', () => request.destroy())
    request.end(body)
}

function reportStarted() {
    const address = server && server.address()
    if (!address || typeof address !== 'object') return
    send('serverStarted', {
        address: `http://127.0.0.1:${address.port}`,
        token,
        pid: process.pid,
        version: process.version,
        runtimePath: runtimePath || '',
        arch: process.arch,
    })
}

function serveHealth(req, res) {
    req.resume()
    const actual = Buffer.from(String(req.headers['x-catvod-token'] || ''))
    const expected = Buffer.from(token || '')
    if (req.method !== 'GET' || !expected.length || actual.length !== expected.length || !crypto.timingSafeEqual(actual, expected)) {
        res.writeHead(403)
        return res.end()
    }
    res.setHeader('Content-Type', 'application/json')
    res.end(JSON.stringify({ value: 6 * 7, pid: process.pid, version: process.version }))
}

// ---- 2.5.0：标准 CommonJS 单源插件（TASK-05）
// 老插件形态：module.exports = { init(extend){}, homeContent(filter){}, searchContent(wd, quick, pg){}, ... }
// 或导出类（class Spider { ... }）；也允许插件自己在模块顶层调 globalThis.catVodRegisterSpider(route, spider)。

const customSpiders = new Map()
const JSON_MIME = 'application/json; charset=utf-8'

function normalizeRoute(route) {
    let value = String(route || '').trim()
    if (!value) return ''
    if (!value.startsWith('/')) value = '/' + value
    while (value.length > 1 && value.endsWith('/')) value = value.slice(0, -1)
    return value
}

function instantiate(exported) {
    let spider = exported && typeof exported === 'object' && exported.default !== undefined ? exported.default : exported
    if (typeof spider === 'function') {
        try {
            spider = new spider()
        } catch (error) {
            spider = spider()
        }
    }
    return spider
}

globalThis.catVodRegisterSpider = (route, spider) => {
    const key = normalizeRoute(route)
    if (!key || key === '/') return false
    const instance = instantiate(spider)
    if (!instance || (typeof instance !== 'object' && typeof instance !== 'function')) return false
    customSpiders.set(key, instance)
    return true
}

function findCustomRoute(pathname) {
    let hit = ''
    for (const route of customSpiders.keys()) {
        if (pathname === route || pathname.startsWith(route + '/')) {
            if (route.length > hit.length) hit = route
        }
    }
    return hit
}

function sanitizeFileName(filename) {
    const value = String(filename || 'spider.js').replace(/\\/g, '/')
    const base = value.substring(value.lastIndexOf('/') + 1)
    return base && base.endsWith('.js') ? base : (base ? base + '.js' : 'spider.js')
}

function loadPlugin(route, source, filename) {
    const key = normalizeRoute(route)
    if (!key || key === '/') throw new Error('Invalid plugin route')
    if (typeof source !== 'string' || !source.trim()) throw new Error('Empty plugin source')
    const file = path.join(dataRoot, 'plugins', sanitizeFileName(filename))
    const module = new Module(file, null)
    module.filename = file
    module.paths = typeof Module._nodeModulePaths === 'function' ? Module._nodeModulePaths(path.dirname(file)) : []
    const requireFrom = typeof Module.createRequire === 'function' ? Module.createRequire(file) : require
    const wrapper = vm.compileFunction(source, ['exports', 'require', 'module', '__filename', '__dirname'], { filename: file })
    wrapper.call(module.exports, module.exports, requireFrom, module, file, path.dirname(file))
    module.loaded = true
    if (!customSpiders.has(key)) {
        const spider = instantiate(module.exports)
        if (!spider || (typeof spider !== 'object' && typeof spider !== 'function')) throw new Error('Plugin exports no spider')
        globalThis.catVodRegisterSpider(key, spider)
    }
    return key
}

function readBody(req) {
    return new Promise(resolve => {
        const chunks = []
        let size = 0
        req.on('data', chunk => {
            size += chunk.length
            if (size > 8 * 1024 * 1024) return
            chunks.push(chunk)
        })
        req.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')))
        req.on('error', () => resolve(''))
    })
}

async function readJson(req) {
    const text = await readBody(req)
    if (!text) return {}
    try {
        const value = JSON.parse(text)
        return value && typeof value === 'object' ? value : {}
    } catch (error) {
        return {}
    }
}

function authorized(req) {
    const actual = Buffer.from(String(req.headers['x-catvod-token'] || ''))
    const expected = Buffer.from(token || '')
    return expected.length > 0 && actual.length === expected.length && crypto.timingSafeEqual(actual, expected)
}

function respondRaw(res, status, mime, body) {
    const buffer = Buffer.isBuffer(body) ? body : Buffer.from(body === undefined || body === null ? '' : String(body), 'utf8')
    res.writeHead(status, { 'Content-Type': mime, 'Content-Length': buffer.length })
    res.end(buffer)
}

function respondJson(res, status, value) {
    respondRaw(res, status, JSON_MIME, typeof value === 'string' ? value : JSON.stringify(value === undefined ? {} : value))
}

function respondError(res, status, error) {
    const message = String(error && (error.message || error) || error).split('\n')[0]
    respondJson(res, status, { success: false, code: -1, message })
}

async function callSpider(spider, name, args) {
    const fn = spider[name]
    if (typeof fn !== 'function') return { missing: true }
    let value = fn.apply(spider, args || [])
    if (value && typeof value.then === 'function') value = await value
    return { value }
}

async function handleAdmin(req, res) {
    if (req.method !== 'POST' || !authorized(req)) return respondJson(res, 403, { success: false, code: -1 })
    const body = await readJson(req)
    try {
        loadPlugin(body.route, body.source, body.filename)
        respondJson(res, 200, { success: true, code: 0 })
    } catch (error) {
        respondError(res, 500, error)
    }
}

function toText(value) {
    if (typeof value === 'string') return value
    if (value === undefined || value === null) return ''
    return JSON.stringify(value)
}

async function handleProxy(spider, req, res) {
    const parsed = new URL(req.url, 'http://127.0.0.1')
    const params = {}
    for (const [key, value] of parsed.searchParams.entries()) params[key] = value
    const fn = typeof spider.localProxy === 'function' ? spider.localProxy : spider.proxy
    if (typeof fn !== 'function') return respondRaw(res, 404, 'text/plain', '')
    let result = fn.call(spider, params)
    if (result && typeof result.then === 'function') result = await result
    if (!Array.isArray(result) || result.length < 3) return respondRaw(res, 404, 'text/plain', '')
    const status = Number(result[0]) || 200
    const mime = String(result[1] || 'application/octet-stream')
    const content = result[2]
    const headers = result[3] && typeof result[3] === 'object' ? result[3] : {}
    const base64 = result[4] === 1 || result[4] === '1' || result[4] === true
    let buffer
    if (Buffer.isBuffer(content)) buffer = content
    else if (typeof content === 'string') buffer = base64 ? Buffer.from(content.replace(/^base64,/, ''), 'base64') : Buffer.from(content, 'utf8')
    else buffer = Buffer.from(content === undefined || content === null ? '' : String(content), 'utf8')
    const out = { 'Content-Type': mime, 'Content-Length': buffer.length }
    for (const name of Object.keys(headers)) {
        if (name && String(name).toLowerCase() !== 'content-length') out[name] = String(headers[name])
    }
    res.writeHead(status, out)
    res.end(buffer)
}

async function handleCustom(req, res, pathname) {
    const route = findCustomRoute(pathname)
    const spider = customSpiders.get(route)
    const action = pathname.slice(route.length).replace(/^\/+/, '')
    if (action === 'proxy') return handleProxy(spider, req, res)
    const body = req.method === 'POST' ? await readJson(req) : {}
    let result
    switch (action) {
        case 'init':
            result = await callSpider(spider, 'init', [body.extend !== undefined ? body.extend : (body.ext === undefined ? '' : body.ext)])
            if (result.missing) return respondJson(res, 404, { success: false, code: -1 })
            return respondJson(res, 200, { success: true, code: 0 })
        case 'home':
            result = await callSpider(spider, 'homeContent', [!!body.filter])
            break
        case 'homeVod':
            result = await callSpider(spider, 'homeVideoContent', [])
            break
        case 'category':
            result = await callSpider(spider, 'categoryContent', [body.id, body.page === undefined ? '1' : body.page, !!body.filter, body.filters && typeof body.filters === 'object' ? body.filters : {}])
            break
        case 'detail':
            result = await callSpider(spider, 'detailContent', [Array.isArray(body.id) ? body.id : [body.id]])
            break
        case 'search':
            result = await callSpider(spider, 'searchContent', [body.wd === undefined ? '' : body.wd, !!body.quick, body.page === undefined ? '1' : body.page])
            break
        case 'play':
            result = await callSpider(spider, 'playerContent', [body.flag === undefined ? '' : body.flag, body.id === undefined ? '' : body.id, Array.isArray(body.flags) ? body.flags : []])
            break
        case 'live':
            result = await callSpider(spider, 'liveContent', [body.url === undefined ? '' : body.url])
            break
        case 'action':
            result = await callSpider(spider, 'action', [body.action === undefined ? '' : body.action])
            break
        case 'support': {
            const clip = body.clip === undefined ? '' : String(body.clip)
            if (!clip) {
                result = await callSpider(spider, 'manualVideoCheck', [])
                if (result.missing) return respondJson(res, 404, { success: false, code: -1 })
                return respondJson(res, 200, result.value === false ? 'false' : 'true')
            }
            result = await callSpider(spider, 'isVideoFormat', [clip])
            if (result.missing) return respondJson(res, 404, { success: false, code: -1 })
            return respondJson(res, 200, result.value ? 'true' : 'false')
        }
        default:
            return respondJson(res, 404, { success: false, code: -1 })
    }
    if (result.missing) return respondJson(res, 404, { success: false, code: -1 })
    respondJson(res, 200, toText(result.value))
}

globalThis.catDartServerPort = () => bridgePort
globalThis.catServerFactory = handler => {
    server = http.createServer((req, res) => {
        const pathname = req.url.split('?', 1)[0]
        if (pathname === '/__catvod_health') return serveHealth(req, res)
        if (pathname === '/__catvod_load_plugin') return handleAdmin(req, res).catch(error => respondError(res, 500, error))
        if (findCustomRoute(pathname)) return handleCustom(req, res, pathname).catch(error => respondError(res, 500, error))
        return handler(req, res)
    })
    const listen = server.listen.bind(server)
    server.listen = (...args) => {
        const callback = typeof args[args.length - 1] === 'function' ? args[args.length - 1] : undefined
        return listen({ host: '127.0.0.1', port: 0, exclusive: true }, callback)
    }
    server.once('listening', reportStarted)
    return server
}

async function main() {
    const configModule = require(path.resolve(configPath))
    const indexModule = require(path.resolve(indexPath))
    const config = configModule && (configModule.default || configModule)
    const runtime = indexModule && (indexModule.default || indexModule)
    if (!runtime || typeof runtime.start !== 'function') throw new Error('Node bundle does not export start()')
    await runtime.start(config)
}

main().catch(error => {
    send('nodeError', { message: String(error && (error.stack || error.message) || error), token })
    setTimeout(() => process.exit(1), 100)
})
