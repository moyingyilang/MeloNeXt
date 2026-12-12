package com.melonext.source

/**
 * 宿主注入给音源脚本的运行时（JS 侧）。
 *
 * 为什么要有这一层：lx 的音源脚本并不是纯计算 —— 它要 `lx.request` 发请求、
 * 要 `lx.utils.crypto` 做签名、要 `lx.utils.buffer`/`zlib` 解压，还要通过
 * `lx.on` / `lx.send` 跟宿主收发事件。这些能力 QuickJS 本身都没有（它只是个引擎，
 * 没有宿主 API），所以要在这里补出一份"看起来像 lx"的宿主环境。
 *
 * 桥接约定（Kotlin 侧对应 [UserApiEngine]）：
 *
 * | JS 调用 | Kotlin 侧 |
 * |---|---|
 * | `__native.request(url, optionsJson, cbId)` | 异步发 HTTP，完成后回调 `__lxns_httpDone` |
 * | `__native.send(action, dataJson)` | 脚本 → 宿主的事件（`inited`、`updateAlert`） |
 * | `__native.resolve(reqId, ok, payloadJson)` | 宿主 → 脚本请求的应答 |
 * | `__native.takePayload(reqId)` | 取这次请求的参数（避免把 JSON 拼进代码） |
 *
 * **数据只走 JSON 字符串**：QuickJS 的 Java 桥只能可靠地传字符串/数字/布尔，
 * 直接把对象塞回去会变成无法预期的代理对象。所以约定：所有结构化数据都是 JSON 文本，
 * 二进制用 base64 文本。
 */
object LxRuntime {

    /** lx 兼容接口的版本。与桌面版对齐（脚本里可能按它分支）。 */
    const val VERSION = "2.0.0"

    val BOOTSTRAP_JS: String = """
(function () {
  "use strict";
  var native = __native;
  var handlers = Object.create(null);
  var callbacks = Object.create(null);
  var timers = Object.create(null);
  var seq = 0;

  function nextId(prefix) { seq += 1; return prefix + seq; }
  function toStr(e) {
    try {
      if (e && e.message) return String(e.message);
      return String(e);
    } catch (_) { return "unknown error"; }
  }
  function makeErr(msg) {
    var err = msg;
    if (typeof msg === "string") { err = msg; }
    return err;
  }

  // ---------- 二进制 / 文本 ----------
  function b64ToBin(b64) { return native.b64Decode(b64); }
  function binToB64(bin) { return native.b64Encode(bin); }

  function bytesToBin(bytes) {
    var s = "";
    for (var i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i] & 0xff);
    return s;
  }
  function binToBytes(bin) {
    var u = new Uint8Array(bin.length);
    for (var i = 0; i < bin.length; i++) u[i] = bin.charCodeAt(i) & 0xff;
    return u;
  }

  function utf8Encode(str) { return binToBytes(native.utf8ToBin(String(str))); }
  function utf8Decode(bytes) { return native.binToUtf8(bytesToBin(bytes)); }

  function hexToBytes(hex) {
    var u = new Uint8Array(hex.length >> 1);
    for (var i = 0; i < u.length; i++) u[i] = parseInt(hex.substr(i * 2, 2), 16);
    return u;
  }
  function bytesToHex(bytes) {
    var s = "";
    for (var i = 0; i < bytes.length; i++) s += (bytes[i] < 16 ? "0" : "") + bytes[i].toString(16);
    return s;
  }

  // 标准库缺失的几个：脚本里很常见
  globalThis.atob = function (b64) { return b64ToBin(b64); };
  globalThis.btoa = function (bin) { return binToB64(bin); };
  globalThis.TextEncoder = function () {
    this.encoding = "utf-8";
    this.encode = function (s) { return utf8Encode(s); };
  };
  globalThis.TextDecoder = function () {
    this.encoding = "utf-8";
    this.decode = function (b) { return utf8Decode(b); };
  };

  // ---------- 定时器 ----------
  // QuickJS 不带事件循环，宿主得替它跑：JS 侧只登记回调，由 Kotlin 定时回调回来。
  globalThis.setTimeout = function (fn, delay) {
    var id = nextId("t");
    timers[id] = fn;
    native.timer(id, String(delay | 0));
    return id;
  };
  globalThis.clearTimeout = function (id) { delete timers[id]; };

  globalThis.__lxns_timer = function (id) {
    var fn = timers[id];
    if (fn) {
      delete timers[id];
      try { fn(); } catch (e) { native.log("error", "timer: " + toStr(e)); }
    }
  };

  // ---------- 网络 ----------
  function request(url, options, callback) {
    var opts = options;
    if (typeof options === "function") { callback = options; opts = {}; }
    if (!opts) opts = {};
    var cbId = nextId("r");
    if (typeof callback === "function") callbacks[cbId] = callback;
    var optsJson;
    try { optsJson = JSON.stringify({ method: opts.method, headers: opts.headers, body: opts.body, timeout: opts.timeout }); }
    catch (e) { optsJson = "{}"; }
    native.request(String(url), optsJson, cbId);
  }

  globalThis.__lxns_httpDone = function (cbId, errJson, resJson) {
    var cb = callbacks[cbId];
    delete callbacks[cbId];
    if (typeof cb !== "function") return;
    var err = null;
    var res = null;
    try { if (errJson !== "" ) err = makeErr(JSON.parse(errJson).message); } catch (e) { err = errJson; }
    if (errJson === "null") err = null;
    try { res = resJson ? JSON.parse(resJson) : null; } catch (e) { res = null; }
    try { cb(err, res); } catch (e) { native.log("error", "request callback: " + toStr(e)); }
  };

  // fetch 垫片：有的脚本直接用 fetch，返回一个够用的 Response
  globalThis.fetch = function (url, init) {
    init = init || {};
    return new Promise(function (resolve, reject) {
      request(url, { method: init.method || "GET", headers: init.headers, body: init.body }, function (err, resp) {
        if (err) return reject(new Error(toStr(err)));
        resolve({
          ok: resp.statusCode >= 200 && resp.statusCode < 300,
          status: resp.statusCode,
          statusText: resp.statusMessage,
          headers: {
            get: function (k) {
              var hs = resp.headers || {};
              var key = String(k).toLowerCase();
              for (var n in hs) if (n.toLowerCase() === key) return hs[n];
              return null;
            }
          },
          text: function () { return Promise.resolve(resp.body); },
          json: function () { return Promise.resolve(JSON.parse(resp.body)); }
        });
      });
    });
  };

  // ---------- lx.utils ----------
  var bufferNamespace = {
    from: function (data, encoding) {
      if (data instanceof Uint8Array) return data;
      if (data instanceof ArrayBuffer) return new Uint8Array(data);
      if (typeof data === "string") {
        var enc = String(encoding || "utf8").toLowerCase();
        if (enc === "base64") return binToBytes(b64ToBin(data));
        if (enc === "hex") return hexToBytes(data);
        return utf8Encode(data);
      }
      if (Array.isArray(data)) return new Uint8Array(data);
      return utf8Encode(String(data));
    },
    to: function (data, encoding) {
      var bytes = data instanceof Uint8Array ? data : bufferNamespace.from(data);
      var enc = String(encoding || "utf8").toLowerCase();
      if (enc === "base64") return binToB64(bytesToBin(bytes));
      if (enc === "hex") return bytesToHex(bytes);
      return utf8Decode(bytes);
    },
    bufToString: function (buf, encoding) { return bufferNamespace.to(buf, encoding); },
    concat: function (list) {
      var len = 0, i;
      for (i = 0; i < list.length; i++) len += list[i].length;
      var out = new Uint8Array(len);
      var off = 0;
      for (i = 0; i < list.length; i++) { out.set(list[i], off); off += list[i].length; }
      return out;
    }
  };

  var zlib = {
    inflate: function (data) { return binToBytes(b64ToBin(native.zlibInflate(binToB64(bytesToBin(bufferNamespace.from(data)))))); },
    deflate: function (data) { return binToBytes(b64ToBin(native.zlibDeflate(binToB64(bytesToBin(bufferNamespace.from(data)))))); }
  };

  var crypto = {
    md5: function (str) { return native.md5(String(str)); },
    sha1: function (str) { return native.sha1(String(str)); },
    sha256: function (str) { return native.sha256(String(str)); },
    hmacSha1: function (text, key) { return native.hmacSha1(String(text), String(key)); },
    randomBytes: function (size) { return binToBytes(b64ToBin(native.randomB64(String(size | 0)))); },
    aesEncrypt: function (buffer, mode, key, iv) {
      return binToBytes(b64ToBin(native.aes("1", binToB64(bytesToBin(bufferNamespace.from(buffer))), String(mode), String(key), iv == null ? "" : String(iv))));
    },
    aesDecrypt: function (buffer, mode, key, iv) {
      return binToBytes(b64ToBin(native.aes("0", binToB64(bytesToBin(bufferNamespace.from(buffer))), String(mode), String(key), iv == null ? "" : String(iv))));
    },
    rsaEncrypt: function (buffer, key) {
      return binToBytes(b64ToBin(native.rsaEncrypt(binToB64(bytesToBin(bufferNamespace.from(buffer))), String(key))));
    }
  };

  var utils = {
    buffer: bufferNamespace,
    zlib: zlib,
    crypto: crypto,
    str2b64: function (s) { return binToB64(native.utf8ToBin(String(s))); },
    b642str: function (b64) { return native.binToUtf8(b64ToBin(String(b64))); }
  };

  // ---------- lx 本体 ----------
  var EVENT_NAMES = { request: "request", inited: "inited", updateAlert: "updateAlert" };

  globalThis.lx = {
    version: "${VERSION}",
    env: "mobile",
    EVENT_NAMES: EVENT_NAMES,
    request: request,
    fetch: globalThis.fetch,
    on: function (name, handler) { handlers[name] = handler; },
    off: function (name) { delete handlers[name]; },
    send: function (action, data) {
      try { native.send(String(action), JSON.stringify(data === undefined ? null : data)); }
      catch (e) { native.log("error", "send: " + toStr(e)); }
    },
    utils: utils,
    crypto: crypto
  };
  // 有些脚本用 globalThis.lx 之外的入口
  globalThis.window = globalThis;
  globalThis.self = globalThis;

  globalThis.console = {
    log: function () { native.log("log", Array.prototype.join.call(arguments, " ")); },
    info: function () { native.log("info", Array.prototype.join.call(arguments, " ")); },
    warn: function () { native.log("warn", Array.prototype.join.call(arguments, " ")); },
    error: function () { native.log("error", Array.prototype.join.call(arguments, " ")); }
  };

  // ---------- 宿主 → 脚本 ----------
  globalThis.__lxns_dispatch = function (reqId) {
    var payload;
    try { payload = JSON.parse(native.takePayload(reqId)); }
    catch (e) { native.resolve(reqId, "0", JSON.stringify({ message: "参数解析失败: " + toStr(e) })); return; }

    var handler = handlers[EVENT_NAMES.request];
    if (typeof handler !== "function") {
      native.resolve(reqId, "0", JSON.stringify({ message: "音源脚本没有注册 request 处理器" }));
      return;
    }
    var ret;
    try { ret = handler(payload); }
    catch (e) { native.resolve(reqId, "0", JSON.stringify({ message: toStr(e) })); return; }

    Promise.resolve(ret).then(
      function (value) {
        try { native.resolve(reqId, "1", JSON.stringify(value === undefined ? null : value)); }
        catch (e) { native.resolve(reqId, "0", JSON.stringify({ message: "返回值无法序列化: " + toStr(e) })); }
      },
      function (e) { native.resolve(reqId, "0", JSON.stringify({ message: toStr(e) })); }
    );
  };
})();
""".trimIndent()
}
