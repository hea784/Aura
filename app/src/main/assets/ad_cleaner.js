/**
 * Aura 站内广告清理器（cosmetic + DOM 兜底）
 * 注入时机：document-start（CSS 隐藏）+ DOMContentLoaded / 定时（结构清理）
 * 目标：请求级拦截拦不住的「站内自渲染广告位」——
 *   1. 直投图片/视频广告（同域，无第三方请求）
 *   2. iframe 广告位（about:blank / srcdoc 内联）
 *   3. 推广卡片（含"广告/推广/赞助"标记的容器）
 * 纪律：只删高置信度广告节点，不做全站文本扫描，避免误删正文。
 */
(function () {
  if (window.__auraAdClean) return;
  window.__auraAdClean = true;

  var AD_TEXT = /^(广告|推广|赞助|advertisement|sponsored|ad)$/i;
  var AD_ATTR = [
    'data-ad', 'data-ads', 'data-ad-slot', 'data-ad-unit', 'data-ad-client',
    'data-google-query-id', 'data-advertisement', 'data-promoted'
  ];
  var AD_CLASS = /(^|[\s_-])(ad|ads|adv|advert|advertisement|adsbygoogle|sponsor|promoted|preroll|midroll)([\s_-]|$)/i;
  var KEEP_TAG = /^(HTML|BODY|HEAD|MAIN|ARTICLE|SECTION|NAV|HEADER|FOOTER)$/;

  function isAdNode(el) {
    if (!el || el.nodeType !== 1) return false;
    if (KEEP_TAG.test(el.tagName)) return false;
    // 尺寸过滤：真正的广告位通常有明确尺寸；0 尺寸多半是统计像素，交给请求层
    var r = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
    if (r && r.width < 40 && r.height < 40) return false;
    for (var i = 0; i < AD_ATTR.length; i++) {
      if (el.hasAttribute(AD_ATTR[i])) return true;
    }
    var cls = (el.className && el.className.baseVal !== undefined)
      ? el.className.baseVal : (el.className || '');
    if (typeof cls === 'string' && cls.length < 120 && AD_CLASS.test(cls)) return true;
    // iframe 广告位：无 src 或内联 srcdoc
    if (el.tagName === 'IFRAME') {
      var src = el.getAttribute('src') || '';
      if (!src || src === 'about:blank' || el.hasAttribute('srcdoc')) return true;
    }
    // 推广标记：找容器内的"广告"角标（只认极短文本节点）
    var badge = el.querySelector && el.querySelector('span,i,em,b');
    if (badge && badge.textContent && badge.textContent.trim().length <= 6 &&
        AD_TEXT.test(badge.textContent.trim())) return true;
    return false;
  }

  function sweep() {
    var removed = 0;
    var all = document.querySelectorAll('div,ins,iframe,aside,section,figure');
    for (var i = 0; i < all.length; i++) {
      var el = all[i];
      if (!el.isConnected) continue;
      if (isAdNode(el)) {
        // 从最近的可删容器开始删，避免留下空壳留白
        var target = el;
        var p = el.parentElement;
        if (p && !KEEP_TAG.test(p.tagName) && p.children.length <= 2) target = p;
        target.style.setProperty('display', 'none', 'important');
        target.setAttribute('data-aura-removed', '1');
        removed++;
      }
    }
    return removed;
  }

  function run() {
    try { sweep(); } catch (e) {}
    // 动态插入的广告位：MutationObserver 增量清理（节流 300ms）
    if (window.MutationObserver && !window.__auraAdObs) {
      var pending = false;
      var obs = new MutationObserver(function () {
        if (pending) return;
        pending = true;
        setTimeout(function () { pending = false; run(); }, 300);
      });
      window.__auraAdObs = obs;
      obs.observe(document.documentElement, { childList: true, subtree: true });
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', run, { once: true });
  } else {
    run();
  }
  // 首屏后补两轮：懒加载广告位常在此刻挂载
  setTimeout(run, 1200);
  setTimeout(run, 3000);
})();
