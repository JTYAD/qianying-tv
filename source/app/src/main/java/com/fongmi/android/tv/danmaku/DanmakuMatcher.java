package com.fongmi.android.tv.danmaku;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 弹幕候选标题的纯文本匹配器（2.4.4：借鉴 logvar-danmu 的「查询解析 → 标题判定 → 季号/年份 → 集号打分」分层判定链）。
 *
 * 纯静态、无 Android 依赖（不用 android.text.TextUtils；Trans.t2s 用 try/catch(Throwable) 包住，JVM 自测时可缺类降级）。
 * 只用于「给候选打分、排序降权」，绝不删除候选。
 */
public final class DanmakuMatcher {

    /** 1.2 英文季号：S01 / S01E05（前后不能是字母数字）。 */
    private static final Pattern P_SEASON_EN = Pattern.compile("(?i)(?:^|[^a-z0-9])S(\\d{1,2})(?:E\\d{1,3})?(?![a-z0-9])");
    /** 1.2 中文季号：第N季 / 第N期 / 第N部（「部分」不算）。 */
    private static final Pattern P_SEASON_CN = Pattern.compile("第\\s*([0-9一二三四五六七八九十零壹贰叁肆伍陆柒捌玖拾]+)\\s*[季期部]");
    /** 1.3 标题噪声词（只用于清洗变体与降权，绝不用于过滤候选）。 */
    private static final Pattern P_NOISE = Pattern.compile("(?i)(花絮|预告|特辑|幕后|彩蛋|番外|片花|片尾曲|插曲|OST|MV|速看|看点|解说|吐槽|盘点|回放|加更|会员(专享|加长|版)?|抢先(看|版)?|精编|短剧|臻彩|真彩|高清|标清|超清|无修|未删减|完整版|中字|字幕|助听|国语|国配|中配|粤语|粤配|台配|日语|日配|原声|原版|特别篇|OV[AE]|SP)");
    /** 1.4 年份：(2024) / （2024） / 裸 2024。 */
    private static final Pattern P_YEAR = Pattern.compile("[\\(（]\\s*(?:19|20)\\d{2}\\s*[\\)）]|\\b(?:19|20)\\d{2}\\b");
    /** 1.4 baseTitle：去掉 season/s/第 + 数字 + (季|期|部) 片段。 */
    private static final Pattern P_STRIP_SEASON = Pattern.compile("(?i)(?:season|s|第)\\s*[0-9一二三四五六七八九十壹贰叁肆伍陆柒捌玖拾]+\\s*(?:季|期|部(?!分))?");
    /** 1.6 集标题噪声（预告/花絮/特别篇/PV 等）。 */
    private static final Pattern P_EP_NOISE = Pattern.compile("(?i)(预告|花絮|彩蛋|先导|片头|片尾|特别篇|OV[AE]|SP|PV)");
    /** 1.6 取集号数字。 */
    private static final Pattern P_DIGITS = Pattern.compile("(\\d{1,4})");
    /** 1.6 裸数字边界（只认独立数字，避免 第15集 误命中 5）。 */
    private static final Pattern P_BARE_YEAR = Pattern.compile("(?:19|20)\\d{2}");

    private DanmakuMatcher() {
    }

    // ---------------------------------------------------------------- 1.1 normalize

    public static String normalize(String s) {
        if (s == null) return "";
        String value = s;
        try {
            // Trans.t2s(String) 在非 TW 系统上是直通（pass() = !ENABLE），这里直接调两参重载强制繁→简，
            // 保证「繁體片名」和「简体候选」能对得上；JVM 自测时 Trans 若缺失会抛 Throwable → 降级为原串。
            String converted = com.github.catvod.utils.Trans.t2s(false, s);
            if (converted != null) value = converted;
        } catch (Throwable ignored) {
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '\uFF01' && c <= '\uFF5E') c = (char) (c - 0xFEE0);
            else if (c == '\u3000') c = ' ';
            sb.append(c);
        }
        return sb.toString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\u4e00-\u9fff]+", "");
    }

    // ---------------------------------------------------------------- 1.2 parseSeason / cnToInt

    public static Integer parseSeason(String text) {
        if (text == null || text.isEmpty()) return null;
        Matcher m = P_SEASON_EN.matcher(text);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (Exception ignored) {
            }
        }
        m = P_SEASON_CN.matcher(text);
        if (m.find()) {
            int value = cnToInt(m.group(1));
            if (value >= 0) return value;
        }
        return null;
    }

    /** 0–99 的中文数字（含大写）或阿拉伯数字 → int；无法解析返回 -1。 */
    public static int cnToInt(String s) {
        if (s == null || s.isEmpty()) return -1;
        int total = 0;
        int current = -1;
        int seen = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                current = c - '0';
                seen++;
                continue;
            }
            int d = cnDigit(c);
            if (d >= 0) {
                current = d;
                seen++;
                continue;
            }
            if (c == '十' || c == '拾') {
                total += (current < 0 ? 1 : current) * 10;
                current = -1;
                seen++;
                continue;
            }
            return -1;
        }
        if (seen == 0) return -1;
        if (current >= 0) total += current;
        return total;
    }

    private static int cnDigit(char c) {
        switch (c) {
            case '零': case '〇':
                return 0;
            case '一': case '壹':
                return 1;
            case '二': case '贰': case '貳':
                return 2;
            case '三': case '叁': case '參':
                return 3;
            case '四': case '肆':
                return 4;
            case '五': case '伍':
                return 5;
            case '六': case '陆': case '陸':
                return 6;
            case '七': case '柒':
                return 7;
            case '八': case '捌':
                return 8;
            case '九': case '玖':
                return 9;
            default:
                return -1;
        }
    }

    // ---------------------------------------------------------------- 1.3 stripNoise

    public static String stripNoise(String title) {
        if (title == null) return "";
        return P_NOISE.matcher(title).replaceAll("").trim();
    }

    // ---------------------------------------------------------------- 1.4 查询解析

    public static final class TitleQuery {
        public final String rawNorm;
        public final String baseNorm;
        public final String yearQuery;
        public final boolean hasYear;
        public final Integer querySeason;
        public final List<String> qList;

        TitleQuery(String rawNorm, String baseNorm, String yearQuery, boolean hasYear, Integer querySeason, List<String> qList) {
            this.rawNorm = rawNorm;
            this.baseNorm = baseNorm;
            this.yearQuery = yearQuery;
            this.hasYear = hasYear;
            this.querySeason = querySeason;
            this.qList = Collections.unmodifiableList(qList);
        }
    }

    public static TitleQuery parseQuery(String name, String episode) {
        String raw = name == null ? "" : name;
        Integer querySeason = parseSeason(raw);
        if (querySeason == null) querySeason = parseSeason(episode);
        String baseTitle = P_STRIP_SEASON.matcher(raw).replaceAll("").trim();
        if (baseTitle.isEmpty()) baseTitle = raw;
        String noiseFree = stripNoise(baseTitle);
        if (noiseFree.isEmpty()) noiseFree = baseTitle;
        boolean hasYear = P_YEAR.matcher(baseTitle).find();
        String yearStripped = P_YEAR.matcher(baseTitle).replaceAll("").trim();
        List<String> qList = new ArrayList<>();
        addQuery(qList, normalize(raw));
        addQuery(qList, normalize(baseTitle));
        addQuery(qList, normalize(noiseFree));
        addQuery(qList, normalize(yearStripped));
        return new TitleQuery(normalize(raw), normalize(baseTitle), normalize(yearStripped), hasYear, querySeason, qList);
    }

    private static void addQuery(List<String> list, String value) {
        if (value == null || value.isEmpty()) return;
        if (!list.contains(value)) list.add(value);
    }

    // ---------------------------------------------------------------- 1.5 标题判定

    public static final class MatchResult {
        public final boolean matched;
        public final int score;
        public final String reason;

        MatchResult(boolean matched, int score, String reason) {
            this.matched = matched;
            this.score = score;
            this.reason = reason;
        }
    }

    public static MatchResult match(String candidateTitle, TitleQuery q) {
        if (candidateTitle == null || candidateTitle.isEmpty() || q == null || q.rawNorm.isEmpty()) {
            return new MatchResult(false, 0, "标题或搜索词为空");
        }
        String s = normalize(candidateTitle);
        // 2. 严格匹配
        if (s.equals(q.rawNorm) || (q.querySeason != null && s.startsWith(q.rawNorm + "S" + q.querySeason))) {
            return new MatchResult(true, 100, "严格匹配");
        }
        // 3. 季度校验（一票否决）
        if (q.querySeason != null) {
            Integer ts = parseSeason(candidateTitle);
            if (q.querySeason > 0) {
                if (ts != null && !ts.equals(q.querySeason)) return new MatchResult(false, -100, "季度不一致");
            } else {
                boolean ok = ts != null && ts == 0 && stripSeasonAndYear(candidateTitle).equals(q.baseNorm);
                if (!ok) return new MatchResult(false, -100, "季度不一致");
            }
        }
        // 4. 包含匹配
        String clean = normalize(stripNoise(candidateTitle));
        if (clean.isEmpty()) clean = s;
        for (String v : q.qList) {
            if (clean.contains(v)) return new MatchResult(true, 80, "包含匹配");
        }
        // 5. 有序子序列相似度
        for (String v : q.qList) {
            if (v.length() < 2 || v.matches("[a-z0-9]+")) continue;
            if (Math.abs(clean.length() - v.length()) > Math.max(clean.length(), v.length()) * 0.7) continue;
            int k = orderedSubsequence(clean, v);
            if (k / (double) v.length() > 0.8) {
                return new MatchResult(true, 50 + (int) (30 * k / v.length()), "相似度匹配");
            }
        }
        // 6. 去年份兜底
        if (q.hasYear && !q.yearQuery.isEmpty() && clean.contains(q.yearQuery) && !P_BARE_YEAR.matcher(candidateTitle).find()) {
            return new MatchResult(true, 40, "去年份兜底");
        }
        return new MatchResult(false, 0, "未命中");
    }

    private static int orderedSubsequence(String text, String target) {
        int k = 0;
        for (int i = 0; i < text.length() && k < target.length(); i++) {
            if (text.charAt(i) == target.charAt(k)) k++;
        }
        return k;
    }

    /** 去掉季号片段与年份后 normalize()：给 S00 判定用。 */
    private static String stripSeasonAndYear(String text) {
        if (text == null) return "";
        String value = P_STRIP_SEASON.matcher(text).replaceAll("");
        value = P_YEAR.matcher(value).replaceAll("");
        return normalize(value);
    }

    // ---------------------------------------------------------------- 1.6 集号打分

    public static String digitsOf(String s) {
        if (s == null || s.isEmpty()) return "";
        Matcher m = P_DIGITS.matcher(s);
        if (!m.find()) return "";
        String digits = m.group(1);
        while (digits.length() > 1 && digits.startsWith("0")) digits = digits.substring(1);
        return digits;
    }

    /**
     * 集标题打分（只用于排序）：预告/花絮/特别篇 -50；季号对不上 -100；集号命中 +60。
     *
     * 说明（与执行书第 4 条的落地差异，按验收断言取舍）：
     *  - 集标题未写季号时按第 1 季看待（`episodeScore("第5集","第5集",2) < 0` 的断言要求，expectedSeason > 1 且季号缺失按错季处理）；
     *  - 命中噪声词时不再给 +60（`episodeScore("第5集 预告","第5集",1) < 0`：-50 + 60 会变正）。
     */
    public static int episodeScore(String epTitle, String queryEpisode, Integer expectedSeason) {
        String digits = digitsOf(queryEpisode);
        if (digits.isEmpty()) return 0;
        String title = epTitle == null ? "" : epTitle;
        boolean noisy = P_EP_NOISE.matcher(title).find();
        int score = noisy ? -50 : 0;
        Integer ts = parseSeason(title);
        if (expectedSeason != null) {
            Integer titleSeason = ts == null ? Integer.valueOf(1) : ts;
            if (!titleSeason.equals(expectedSeason)) return -100;
        }
        if (!noisy && hitsEpisode(title, digits)) score += 60;
        return score;
    }

    private static boolean hitsEpisode(String title, String digits) {
        if (digits.isEmpty()) return false;
        if (title.contains("第" + digits + "集") || title.contains("第" + digits + "话") || title.contains("第" + digits + "話")) return true;
        return Pattern.compile("(?<![0-9])0*" + digits + "(?![0-9])").matcher(title).find();
    }
}
