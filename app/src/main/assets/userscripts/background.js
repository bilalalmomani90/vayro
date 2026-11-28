// يسجّل سكربتات المستخدم المفعَّلة كسكربتات محتوى (contentScripts) تعمل على المواقع التي اختارها فقط.
// الإعداد يأتي من التطبيق عبر الرسائل الأصلية، ويُعاد تحميله عند أي تغيير (التطبيق يعيد تشغيل هذه الإضافة).
const NATIVE = "browser";
let registered = [];

function native(message) {
  return browser.runtime.sendNativeMessage(NATIVE, message);
}

// يغلّف كود المستخدم: يسجّل تشغيله، ويلتقط أي خطأ فيه ويرسله لسجل التنفيذ دون كسر الصفحة
function wrap(id, js) {
  return "(function(){" +
    "try{browser.runtime.sendMessage({type:'ran',id:" + id + ",host:location.hostname});}catch(_){}" +
    "try{\n" + js + "\n}catch(e){try{browser.runtime.sendMessage({type:'error',id:" + id + ",message:String(e)});}catch(_){}}" +
    "})();";
}

async function sync() {
  for (const r of registered) {
    try { await r.unregister(); } catch (e) { /* تجاهل */ }
  }
  registered = [];

  let config;
  try {
    config = await native({ type: "config" });
  } catch (e) {
    return; // لا نكسر التصفح إن تعذر الاتصال بالتطبيق
  }
  if (!config || !Array.isArray(config.scripts)) return;

  for (const s of config.scripts) {
    try {
      const options = { matches: s.matches, runAt: s.runAt || "document_idle", allFrames: false };
      if (s.css) options.css = [{ code: s.css }];
      if (s.js) options.js = [{ code: wrap(s.id, s.js) }];
      if (!options.css && !options.js) continue;
      registered.push(await browser.contentScripts.register(options));
    } catch (e) {
      native({ type: "log", id: s.id, ok: false, message: "register: " + String(e) });
    }
  }
}

// رسائل سكربتات المحتوى (تشغيل/خطأ) تُحوَّل إلى سجل التنفيذ في التطبيق
browser.runtime.onMessage.addListener((message) => {
  if (!message || typeof message !== "object") return;
  if (message.type === "ran") native({ type: "log", id: message.id, ok: true, message: String(message.host || "") });
  else if (message.type === "error") native({ type: "log", id: message.id, ok: false, message: String(message.message || "") });
});

sync();
