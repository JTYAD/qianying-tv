# 本地 PY 源测试样例（CMS 风格）
from base.spider import Spider as BaseSpider


class Spider(BaseSpider):

    def getName(self):
        return "本地测试"

    def init(self, extend=""):
        pass

    def homeContent(self, filter):
        return {"class": [{"type_id": "test", "type_name": "测试"}]}

    def homeVideoContent(self):
        return {"list": [{"vod_id": "1", "vod_name": "本地 PY 测试片", "vod_pic": "", "vod_remarks": "本地"}]}

    def categoryContent(self, tid, pg, filter, extend):
        return {"list": [{"vod_id": "1", "vod_name": "本地 PY 测试片", "vod_pic": "", "vod_remarks": "本地"}], "page": 1, "pagecount": 1, "limit": 20, "total": 1}

    def detailContent(self, ids):
        return {"list": [{"vod_id": ids[0], "vod_name": "本地 PY 测试片", "vod_pic": "", "vod_play_from": "local", "vod_play_url": "第1集$http://127.0.0.1/test.m3u8"}]}

    def searchContent(self, key, quick, pg="1"):
        return {"list": [{"vod_id": "1", "vod_name": "本地 PY 测试片", "vod_pic": "", "vod_remarks": "本地"}]}

    def playerContent(self, flag, id, vipFlags):
        return {"parse": 0, "playUrl": "", "url": id}
