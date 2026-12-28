"""供 Kotlin 调用的 Python Spider 会话桥接。"""

import importlib.util
import hashlib
import inspect
import json
import os
import sys
from urllib.parse import urljoin

from base.spider import Net, Spider as BaseSpider, _JsonStore


class Session:
    def __init__(self, path, site_key, extend, script_url, work_dir):
        self.path = path
        self.site_key = site_key
        self.extend = extend or ""
        self.script_url = script_url or ""
        self.work_dir = work_dir
        os.makedirs(self.work_dir, exist_ok=True)
        self._spider = self._load()
        self._inject()
        self._load_dependencies()
        init = getattr(self._spider, "init", None)
        if callable(init):
            self._invoke(init, [self.extend])

    def _load(self):
        folder = os.path.dirname(self.path)
        if folder and folder not in sys.path:
            sys.path.append(folder)
        digest = __import__("hashlib").md5(self.path.encode("utf-8")).hexdigest()[:12]
        module_name = "timetv_remote_%s" % digest
        spec = importlib.util.spec_from_file_location(module_name, self.path)
        if spec is None or spec.loader is None:
            raise RuntimeError("无法加载 Python 源文件")
        module = importlib.util.module_from_spec(spec)
        sys.modules[module_name] = module
        spec.loader.exec_module(module)

        cls = getattr(module, "Spider", None)
        if cls is not None:
            return cls()
        for value in vars(module).values():
            if inspect.isclass(value) and issubclass(value, BaseSpider) and value is not BaseSpider:
                return value()
        for value in vars(module).values():
            if isinstance(value, BaseSpider):
                return value
        raise RuntimeError("Python 源未导出 Spider 类")

    def _inject(self):
        script_dir = os.path.dirname(self.path)
        for name, value in {
            "siteKey": self.site_key,
            "extend": self.extend,
            "net": Net(self.site_key, self.work_dir),
            "local": _JsonStore(os.path.join(self.work_dir, "local_%s.json" % (
                hashlib.md5((self.site_key or "default").encode("utf-8")).hexdigest()[:10]
            ))),
            "_script_dir": script_dir,
            "_script_url": self.script_url,
            "_work_dir": self.work_dir,
        }.items():
            try:
                setattr(self._spider, name, value)
            except Exception:
                pass

    def _load_dependencies(self):
        try:
            dependencies = self._spider.getDependence() or []
        except Exception:
            return
        if not isinstance(dependencies, (list, tuple)):
            return
        for name in dependencies:
            if not isinstance(name, str) or not name:
                continue
            relative = name if name.endswith(".py") else "%s.py" % name
            target = os.path.join(os.path.dirname(self.path), relative)
            if os.path.exists(target) or not self.script_url:
                continue
            try:
                import requests
                response = requests.get(urljoin(self.script_url, relative), timeout=15)
                if response.status_code == 200:
                    os.makedirs(os.path.dirname(target), exist_ok=True)
                    with open(target, "wb") as fh:
                        fh.write(response.content)
            except Exception:
                pass

    def _invoke(self, fn, args):
        try:
            signature = inspect.signature(fn)
            positional = [
                p for p in signature.parameters.values()
                if p.kind in (inspect.Parameter.POSITIONAL_ONLY, inspect.Parameter.POSITIONAL_OR_KEYWORD)
            ]
            varargs = any(p.kind == inspect.Parameter.VAR_POSITIONAL for p in signature.parameters.values())
            if not varargs and len(args) > len(positional):
                args = args[:len(positional)]
        except Exception:
            pass
        return fn(*args)

    def call(self, method, args_json):
        try:
            args = json.loads(args_json or "[]")
            fn = getattr(self._spider, method, None)
            if not callable(fn):
                raise RuntimeError("Python 源不支持方法 %s" % method)
            result = self._invoke(fn, args)
            if result is None:
                return ""
            if isinstance(result, str):
                return result
            return json.dumps(result, ensure_ascii=False, default=str)
        except Exception as error:
            raise RuntimeError("%s 执行失败：%s" % (method, error)) from error

    def close(self):
        destroy = getattr(self._spider, "destroy", None)
        if callable(destroy):
            try:
                destroy()
            except Exception:
                pass


def create_session(path, site_key, extend, script_url, work_dir):
    return Session(path, site_key, extend, script_url, work_dir)
