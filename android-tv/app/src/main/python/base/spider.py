"""TVBox / 猫影视 / py 源的基础 Spider 兼容层。

脚本入口保持 `from base.spider import Spider as BaseSpider` 与
`class Spider(BaseSpider)`。这里提供旧 TVBox py 源常见的 fetch/post/html/regStr
以及较新源码使用的 self.net、self.local，让两类脚本都能在应用内运行。
"""

import base64
import hashlib
import importlib.util
import inspect
import json
import os
import re
import sys
import time
from urllib.parse import quote, unquote, urlencode, urljoin, urlparse

try:
    import requests
except Exception:  # pragma: no cover - Chaquopy 包内应始终存在 requests
    requests = None

try:
    from bs4 import BeautifulSoup
except Exception:  # pragma: no cover
    BeautifulSoup = None


class _HtmlCompat:
    """没有 lxml 时的 BeautifulSoup 适配；明确提示不支持 xpath，避免静默返回错类型。"""

    def __init__(self, soup):
        self._soup = soup

    def xpath(self, *args, **kwargs):
        raise RuntimeError(
            "当前内置 Python 运行时未包含 lxml；该源使用了 self.html(...).xpath(...)。"
            "请改用 CSS 选择器（BeautifulSoup.select）或更换不依赖 lxml 的源。"
        )

    def __getattr__(self, name):
        return getattr(self._soup, name)


class _JsonStore:
    def __init__(self, path):
        self._path = path
        self._data = {}
        try:
            with open(path, "r", encoding="utf-8") as fh:
                value = json.load(fh)
                if isinstance(value, dict):
                    self._data = value
        except Exception:
            self._data = {}

    def _save(self):
        try:
            os.makedirs(os.path.dirname(self._path), exist_ok=True)
            with open(self._path, "w", encoding="utf-8") as fh:
                json.dump(self._data, fh, ensure_ascii=False)
        except Exception:
            pass

    def get(self, key, default=None):
        if key in self._data:
            value = self._data[key]
            if isinstance(value, dict) and value.get("__timetv_expires__"):
                if float(value.get("__timetv_expires__", 0)) < time.time():
                    self._data.pop(key, None)
                    return default
                return value.get("value", default)
            return value
        return default

    def set(self, key, value, expires=None):
        if expires:
            self._data[key] = {"value": value, "__timetv_expires__": time.time() + float(expires)}
        else:
            self._data[key] = value
        self._save()

    def delete(self, key):
        self._data.pop(key, None)
        self._save()


class Net:
    """兼容 CatVod `self.net` 的常用子集，返回 dict 而不是 requests.Response。"""

    def __init__(self, site_key, work_dir):
        self.site_key = site_key
        self.work_dir = work_dir
        self._cookies = {}

    def _request(self, url, options=None):
        options = options or {}
        if requests is None:
            return {"error": "requests 未安装", "code": 0, "content": "", "headers": {}}
        try:
            method = str(options.get("method") or "GET").upper()
            headers = dict(options.get("headers") or {})
            headers.setdefault("User-Agent", self.getUserAgent())
            timeout_ms = options.get("timeout") or 10000
            timeout = max(float(timeout_ms) / 1000.0, 0.001)
            params = options.get("params")
            data = options.get("data")
            body = options.get("body")
            kwargs = {}
            if options.get("redirect", 1) in (0, False):
                kwargs["allow_redirects"] = False
            if method == "POST":
                post_type = str(options.get("postType") or "json").lower()
                if body is not None:
                    kwargs["data"] = body
                elif post_type == "form":
                    kwargs["data"] = data
                elif post_type == "form-data":
                    kwargs["files"] = {key: (None, value) for key, value in (data or {}).items()}
                elif data is not None:
                    kwargs["json"] = data
            cookies = options.get("cookies")
            if isinstance(cookies, dict):
                kwargs["cookies"] = {**self._cookies, **cookies}
            elif self._cookies:
                kwargs["cookies"] = dict(self._cookies)
            response = requests.request(
                method, url, headers=headers, params=params, timeout=timeout, **kwargs
            )
            self._cookies.update(response.cookies.get_dict())
            buffer_mode = int(options.get("buffer") or 0)
            if buffer_mode == 3:
                content = response.content
            elif buffer_mode == 2:
                content = base64.b64encode(response.content).decode("ascii")
            elif buffer_mode == 1:
                content = list(response.content)
            else:
                content = response.text
            return {
                "url": response.url,
                "code": response.status_code,
                "headers": dict(response.headers),
                "content": content,
                "error": None,
            }
        except Exception as error:
            return {"url": url, "code": 0, "headers": {}, "content": "", "error": str(error)}

    def req(self, url, options=None):
        return self._request(url, options)

    def json(self, url, options=None):
        result = self._request(url, options)
        if result.get("error"):
            raise RuntimeError(result["error"])
        if not 200 <= int(result.get("code") or 0) < 300:
            raise RuntimeError("HTTP %s" % result.get("code"))
        return json.loads(result.get("content") or "null")

    def get(self, url, options=None):
        opts = dict(options or {})
        opts["method"] = "GET"
        return self._request(url, opts).get("content") or ""

    def post(self, url, data=None, options=None):
        opts = dict(options or {})
        opts["method"] = "POST"
        if data is not None:
            opts["data"] = data
        return self._request(url, opts).get("content") or ""

    def getUserAgent(self):
        return "okhttp/3.12.1"

    def getCookie(self, url):
        return "; ".join("%s=%s" % item for item in self._cookies.items())

    def setCookie(self, url, cookie):
        if not cookie:
            return
        # Set-Cookie 的 Path / Expires / HttpOnly 等属性不能当成 Cookie 发回。
        first = str(cookie).split(";", 1)[0]
        if "=" in first:
            key, value = first.split("=", 1)
            self._cookies[key.strip()] = value.strip()

    def sleep(self, milliseconds):
        time.sleep(max(0, float(milliseconds)) / 1000.0)


class Spider:
    """CatVod Python Spider 的宿主实现。所有方法均可由具体站点覆盖。"""

    def __init__(self):
        self.siteKey = ""
        self.extend = ""
        self._script_dir = ""
        self._script_url = ""
        self._work_dir = ""
        self.net = Net("", "")
        self.local = _JsonStore(os.path.join(os.path.expanduser("~"), ".timetv-local.json"))
        self._cache = None

    # ---------- 生命周期 ----------
    def init(self, extend=""):
        pass

    def destroy(self):
        pass

    def getDependence(self):
        return []

    # ---------- 站点协议 ----------
    def homeContent(self, filter):
        return {"class": []}

    def homeVideoContent(self):
        return {"list": []}

    def categoryContent(self, tid, pg, filter, extend):
        return {"list": [], "page": int(pg or 1), "pagecount": 1, "limit": 20, "total": 0}

    def detailContent(self, ids):
        return {"list": []}

    def searchContent(self, key, quick, pg="1"):
        return {"list": [], "page": int(pg or 1), "pagecount": 1, "limit": 20, "total": 0}

    def playerContent(self, flag, id, vipFlags):
        return {}

    def liveContent(self, url=""):
        return ""

    def action(self, action):
        return {}

    def manualVideoCheck(self):
        return False

    def isVideoFormat(self, url):
        return False

    # ---------- 旧版 TVBox py 源工具 ----------
    def _store(self):
        if self._cache is None:
            self._cache = _JsonStore(
                os.path.join(self._work_dir or os.path.expanduser("~"), "cache_%s.json" % (
                    hashlib.md5((self.siteKey or "default").encode("utf-8")).hexdigest()
                ))
            )
        return self._cache

    def getCache(self, key, default=None):
        return self._store().get(key, default)

    def setCache(self, key, value, expires=None):
        self._store().set(key, value, expires)
        return "succeed"

    def delCache(self, key):
        self._store().delete(key)
        return "succeed"

    def fetch(self, url, headers=None, timeout=10, **kwargs):
        if requests is None:
            raise RuntimeError("requests 未安装")
        h = dict(headers or {})
        h.setdefault("User-Agent", self.net.getUserAgent())
        final_url = urljoin(self._script_url, url) if self._script_url else url
        return requests.get(final_url, headers=h, timeout=timeout, **kwargs)

    def post(self, url, data=None, headers=None, timeout=10, **kwargs):
        if requests is None:
            raise RuntimeError("requests 未安装")
        h = dict(headers or {})
        h.setdefault("User-Agent", self.net.getUserAgent())
        final_url = urljoin(self._script_url, url) if self._script_url else url
        return requests.post(final_url, data=data, headers=h, timeout=timeout, **kwargs)

    def html(self, content):
        try:
            from lxml import etree
            return etree.HTML(content)
        except Exception:
            if BeautifulSoup is None:
                raise RuntimeError("HTML 解析组件不可用")
            return _HtmlCompat(BeautifulSoup(content or "", "html.parser"))

    def regStr(self, reg, src, group=1):
        try:
            match = re.search(reg, src or "", re.S)
            if not match:
                return ""
            return match.group(group) or ""
        except Exception:
            return ""

    def removeHtmlTags(self, src):
        return re.sub(r"<[^>]+>", "", src or "").strip()

    def cleanText(self, src):
        pattern = re.compile("[\U0001F600-\U0001F64F\U0001F300-\U0001F5FF\U0001F680-\U0001F6FF\U0001F1E0-\U0001F1FF]")
        return pattern.sub("", src or "").strip()

    def str2json(self, value):
        return json.loads(value)

    def json2str(self, value):
        return json.dumps(value, ensure_ascii=False)

    def page(self, items, pg, size=20):
        page = max(1, int(pg or 1))
        limit = max(1, int(size or 20))
        total = len(items)
        start = (page - 1) * limit
        return {
            "list": items[start:start + limit],
            "page": page,
            "pagecount": max(1, (total + limit - 1) // limit),
            "limit": limit,
            "total": total,
        }

    def link(self, name, target):
        return {"name": name, "url": target}

    def loadModule(self, name):
        filename = name if str(name).endswith(".py") else "%s.py" % name
        path = os.path.join(self._script_dir, filename)
        if not os.path.exists(path):
            raise FileNotFoundError(filename)
        module_name = "timetv_dep_%s_%s" % (
            hashlib.md5(path.encode("utf-8")).hexdigest()[:10], os.path.splitext(os.path.basename(path))[0]
        )
        spec = importlib.util.spec_from_file_location(module_name, path)
        if spec is None or spec.loader is None:
            raise RuntimeError("无法加载模块 %s" % filename)
        module = importlib.util.module_from_spec(spec)
        sys.modules[module_name] = module
        spec.loader.exec_module(module)
        return module

    def loadSpider(self, name):
        module = self.loadModule(name)
        cls = getattr(module, "Spider", None)
        if cls is None:
            raise RuntimeError("%s 未导出 Spider 类" % name)
        child = cls()
        for attr in ("siteKey", "extend", "net", "local", "_script_dir", "_script_url", "_work_dir"):
            try:
                setattr(child, attr, getattr(self, attr))
            except Exception:
                pass
        return child

    def proxyUrl(self, params=None, local=True):
        # 不创建本地 HTTP 代理；若来源传入原播放 URL 则尽量透传，避免无谓阻断。
        if isinstance(params, dict):
            return str(params.get("url") or "")
        return ""

    def getProxyUrl(self, params=None, local=True):
        return self.proxyUrl(params, local)
