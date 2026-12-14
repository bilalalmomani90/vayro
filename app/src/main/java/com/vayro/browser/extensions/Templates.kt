package com.vayro.browser.extensions

/** قوالب إنشاء إضافة بلا كود: نولّد CSS/JS من مدخلات بسيطة ونتحقق منها. */
object Templates {

    enum class Kind(val key: String) { HIDE("hide"), DARK("dark"), TEXT("text"), SCROLL("scroll"), VIDEO("video") }

    // أحرف المحددات المسموحة فقط (لا أقواس معقوفة ولا فاصلة منقوطة تكسر القاعدة)
    private val SELECTOR = Regex("""^[\w\-.#\[\]=:"'>+~*(),^$| ]+$""")

    /** يعيد (css، المحدد المرفوض). مفاتيح null تدل على النجاح/الفشل. */
    fun hideElements(selectorsText: String): Pair<String?, String?> {
        val selectors = selectorsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (selectors.isEmpty()) return null to ""
        for (s in selectors) {
            if (!SELECTOR.matches(s) || s.contains("url(", ignoreCase = true)) return null to s
        }
        return selectors.joinToString(",\n") + " { display: none !important; }" to null
    }

    /** صفحة داكنة بقلب الألوان، مع إعادة قلب الصور والفيديو كي لا تبدو معكوسة. */
    fun darkMode(): String =
        "html { filter: invert(1) hue-rotate(180deg) !important; background: #fff !important; }\n" +
            "img, video, picture, canvas, svg { filter: invert(1) hue-rotate(180deg) !important; }"

    fun textSize(percent: Int): String = "html { font-size: ${percent.coerceIn(50, 300)}% !important; }"

    /**
     * أزرار الفيديو: شريط عائم يظهر فقط حين توجد عناصر فيديو في الصفحة، فيه سرعات من 0.5 إلى 2
     * (تُطبَّق على كل الفيديوهات وعلى ما يُحمَّل لاحقاً)، وزر لالتقاط الإطار الحالي كصورة PNG تُحفظ بالتنزيلات.
     * الالتقاط يفشل بوضوح مع الفيديو المحمي أو القادم من نطاق آخر، فالمتصفحات تمنع قراءة بكسلاته.
     */
    fun videoSpeedControls(): String = """
        (function () {
          if (window.top !== window) return;
          var ar = (navigator.language || '').indexOf('ar') === 0;
          var speeds = [0.5, 0.75, 1, 1.25, 1.5, 2];
          var current = 1;
          var bar = document.createElement('div');
          bar.style.cssText = 'position:fixed;bottom:72px;right:16px;z-index:2147483647;display:none;gap:4px;' +
            'flex-wrap:wrap;max-width:92vw;background:rgba(16,21,37,.88);padding:6px;border-radius:12px;' +
            'font:13px sans-serif;direction:ltr;align-items:center';
          var buttons = [];
          function paint() {
            buttons.forEach(function (b) { b.style.background = (Number(b.dataset.s) === current) ? '#7657FF' : '#1B2540'; });
          }
          function note(text) {
            var n = document.createElement('span');
            n.textContent = text;
            n.style.cssText = 'color:#fff;padding:0 6px';
            bar.appendChild(n);
            setTimeout(function () { n.remove(); }, 2500);
          }
          function pickVideo() {
            var list = Array.prototype.slice.call(document.querySelectorAll('video'));
            list.sort(function (a, b) {
              var pa = a.paused ? 0 : 1, pb = b.paused ? 0 : 1;
              if (pa !== pb) return pb - pa;
              return (b.videoWidth * b.videoHeight) - (a.videoWidth * a.videoHeight);
            });
            return list[0];
          }
          speeds.forEach(function (s) {
            var b = document.createElement('button');
            b.textContent = s + '\u00D7';
            b.dataset.s = s;
            b.style.cssText = 'border:0;border-radius:8px;padding:6px 8px;color:#fff;background:#1B2540';
            b.addEventListener('click', function () {
              current = s;
              document.querySelectorAll('video').forEach(function (v) { v.playbackRate = s; });
              paint();
            });
            buttons.push(b);
            bar.appendChild(b);
          });
          var cam = document.createElement('button');
          cam.textContent = '\uD83D\uDCF7';
          cam.setAttribute('aria-label', ar ? 'التقاط إطار' : 'Capture frame');
          cam.style.cssText = 'border:0;border-radius:8px;padding:6px 8px;color:#fff;background:#1B2540';
          cam.addEventListener('click', function () {
            var v = pickVideo();
            if (!v || !v.videoWidth) { note(ar ? 'لا يوجد إطار' : 'No frame yet'); return; }
            try {
              var c = document.createElement('canvas');
              c.width = v.videoWidth;
              c.height = v.videoHeight;
              c.getContext('2d').drawImage(v, 0, 0);
              var link = document.createElement('a');
              link.href = c.toDataURL('image/png');
              link.download = 'frame-' + Date.now() + '.png';
              document.documentElement.appendChild(link);
              link.click();
              link.remove();
              note(ar ? 'جارٍ الحفظ' : 'Saving');
            } catch (e) {
              note(ar ? 'فيديو محمي: لا يمكن الالتقاط' : 'Protected video: cannot capture');
            }
          });
          bar.appendChild(cam);
          document.documentElement.appendChild(bar);
          paint();
          function refresh() { bar.style.display = document.querySelector('video') ? 'flex' : 'none'; }
          refresh();
          new MutationObserver(refresh).observe(document.documentElement, { childList: true, subtree: true });
          // فيديو يُحمَّل بعد اختيار السرعة يرث السرعة الحالية
          document.addEventListener('loadedmetadata', function (e) {
            if (e.target && e.target.tagName === 'VIDEO') e.target.playbackRate = current;
          }, true);
        })();
    """.trimIndent()

    /** زر عائم للعودة لأعلى الصفحة. */
    fun scrollTopButton(): String = """
        (function () {
          if (window.top !== window) return;
          var b = document.createElement('button');
          b.textContent = '\u2191';
          b.setAttribute('aria-label', 'Scroll to top');
          b.style.cssText = 'position:fixed;bottom:24px;right:24px;z-index:2147483647;width:44px;height:44px;' +
            'border-radius:22px;border:0;background:#7657FF;color:#fff;font-size:22px;' +
            'box-shadow:0 2px 8px rgba(0,0,0,.35);opacity:.9';
          b.addEventListener('click', function () { window.scrollTo({ top: 0, behavior: 'smooth' }); });
          document.documentElement.appendChild(b);
        })();
    """.trimIndent()
}
