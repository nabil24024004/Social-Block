package com.neosparkx.socialblock.webview

import android.content.Context
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.model.AccountMode
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.model.PlatformWebRules
import java.util.Locale

/**
 * Assembles deterministic document-start and runtime JS/CSS injection bundles for every platform,
 * combining the extracted JS asset files with SocialLite's reverse-engineered DOM/CSS/WebRTC
 * scripts under the shared `Symbol.for('zie1shuld')` namespace.
 */
object JsScriptAssembler {

    const val DESKTOP_CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    const val MOBILE_CHROME_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"

    private val assetCache = HashMap<String, String>()

    fun userAgentFor(platform: Platform): String = when (platform) {
        Platform.SNAPCHAT -> DESKTOP_CHROME_UA
        else -> MOBILE_CHROME_UA
    }

    fun allowedOriginsFor(platform: Platform): Set<String> = when (platform) {
        Platform.INSTAGRAM -> setOf("https://www.instagram.com", "https://instagram.com", "https://*.instagram.com")
        Platform.YOUTUBE -> setOf("https://m.youtube.com", "https://www.youtube.com", "https://youtube.com")
        Platform.TIKTOK -> setOf("https://www.tiktok.com", "https://m.tiktok.com", "https://tiktok.com")
        Platform.SNAPCHAT -> setOf("https://web.snapchat.com", "https://www.snapchat.com")
        Platform.TWITTER -> setOf("https://x.com", "https://mobile.x.com", "https://twitter.com")
        Platform.FACEBOOK -> setOf("https://m.facebook.com", "https://www.facebook.com", "https://facebook.com")
        Platform.LINKEDIN -> setOf("https://www.linkedin.com", "https://linkedin.com")
        Platform.REDDIT -> setOf("https://www.reddit.com", "https://m.reddit.com", "https://reddit.com")
    }

    private fun readAsset(context: Context, assetPath: String): String {
        synchronized(assetCache) {
            assetCache[assetPath]?.let { return it }
            val text = runCatching {
                context.assets.open(assetPath).bufferedReader().use { it.readText() }
            }.getOrDefault("")
            assetCache[assetPath] = text
            return text
        }
    }

    fun buildDocumentStartScript(
        context: Context,
        platform: Platform,
        settings: AppSettingsState
    ): String {
        val sb = StringBuilder()
        val langTag = settings.appLocale.ifBlank { Locale.getDefault().language.ifBlank { "en" } }
        sb.append(buildLocaleOverrideJs(langTag))
        sb.append(SCROLL_RESTORE_JS)
        sb.append(VIDEO_WAKE_LOCK_JS)

        val rules = settings.webRules
        val isKid = settings.accountMode == AccountMode.KID

        when (platform) {
            Platform.YOUTUBE -> {
                if (rules.ytBlockShorts || isKid) sb.append(YT_SHORTS_EARLY_CSS_JS)
                if (rules.ytBackgroundPlay) sb.append(YT_BACKGROUND_VISIBILITY_JS)
            }
            Platform.SNAPCHAT -> {
                sb.append(SNAPCHAT_EARLY_MOCK_JS)
            }
            Platform.INSTAGRAM -> {
                if (rules.igDismissUseAppBanner) sb.append(IG_USE_APP_DISMISSER_V5_JS)
                sb.append(buildInstagramEarlyCss(rules, isKid))
            }
            Platform.FACEBOOK -> {
                sb.append(buildFacebookEarlyCss(rules, isKid))
                sb.append(buildFacebookEarlyHistoryGuard(rules, isKid))
            }
            else -> Unit
        }

        if (settings.webViewDarkMode) {
            sb.append(buildDarkModeCss(platform))
        }
        return sb.toString()
    }

    fun buildPageFinishedScript(
        context: Context,
        platform: Platform,
        settings: AppSettingsState
    ): String {
        val sb = StringBuilder()
        val rules = settings.webRules
        val isKid = settings.accountMode == AccountMode.KID
        val labelsJson = readAsset(context, "kid_web_labels.json").ifBlank { "{}" }

        // Inject shared label picker onto Symbol.for('zie1shuld')
        sb.append(
            """
            (function(){
              var S=(function(){var K=Symbol.for('zie1shuld');var c=window[K];if(!c){c=window[K]={};}return c;})();
              S.labels = $labelsJson;
              S.pickLabels = function(){
                var l=(navigator.language||'en').toLowerCase().split('-')[0];
                return (S.labels && (S.labels[l] || S.labels.en)) || {};
              };
            })();
            """.trimIndent()
        )
        sb.append('\n')

        when (platform) {
            Platform.INSTAGRAM -> {
                if (rules.igDismissUseAppBanner) sb.append(IG_USE_APP_DISMISSER_V5_JS)
                sb.append(buildInstagramEarlyCss(rules, isKid))
                sb.append(buildInstagramRulesJs(rules, isKid))
                if (rules.igSessionBannerEnabled) {
                    sb.append(buildInstagramSessionBannerJs(labelsJson))
                }
                sb.append(readAsset(context, "instagram_feed_play_icon.js")).append('\n')
                sb.append(readAsset(context, "instagram_post_zoom.js")).append('\n')
                if (!rules.igHideComments) {
                    sb.append(readAsset(context, "instagram_comments_open.js")).append('\n')
                    sb.append(readAsset(context, "instagram_comments_panel.js")).append('\n')
                }
                sb.append(readAsset(context, "instagram_page_motion.js")).append('\n')
                if (isKid) {
                    sb.append(readAsset(context, "kid_instagram_polish.js")).append('\n')
                }
            }

            Platform.YOUTUBE -> {
                sb.append(buildYouTubeRulesJs(rules, isKid))
                sb.append(readAsset(context, "youtube/personal.js")).append('\n')
            }

            Platform.FACEBOOK -> {
                sb.append(buildFacebookEarlyCss(rules, isKid))
                sb.append(buildFacebookRulesJs(rules, isKid))
                if (isKid) {
                    val fbCfg = """{"hosts":["m.facebook.com","www.facebook.com","facebook.com"],"bridge":"zie1shuld","effective":{"fb_hideHome":${rules.fbHideHome},"fb_hidePeople":${rules.fbHidePeople},"fb_hideMessenger":${rules.fbHideMessenger},"fb_hideNotifications":${rules.fbHideNotifications},"fb_hideMarketplace":${rules.fbHideMarketplace},"fb_marketplaceMode":${rules.fbMarketplaceMode},"fb_blockAds":${rules.fbBlockAds},"fb_onlyMyNetwork":${rules.fbOnlyMyNetwork}}}"""
                    val fbAsset = readAsset(context, "kid_facebook_controls.js")
                        .replace("__NAMESPACE__", "zie1shuld")
                        .replace("(/*CONFIG*/null)", "($fbCfg)")
                    sb.append(fbAsset).append('\n')
                }
            }

            Platform.TIKTOK -> {
                sb.append(buildTikTokRulesJs(rules, isKid))
            }

            Platform.TWITTER -> {
                sb.append(buildTwitterRulesJs(rules, isKid))
            }

            Platform.LINKEDIN -> {
                sb.append(buildLinkedInRulesJs(rules, isKid))
            }

            Platform.SNAPCHAT -> {
                sb.append(buildSnapchatRulesJs(rules, isKid))
                sb.append(readAsset(context, "kid_snapchat_polish.js")).append('\n')
            }

            Platform.REDDIT -> {
                sb.append(buildRedditRulesJs(rules, isKid))
                sb.append(readAsset(context, "kid_reddit_controls.js")).append('\n')
            }
        }

        if (isKid) {
            sb.append(readAsset(context, "kid_web_controls.js")).append('\n')
        }
        return sb.toString()
    }

    private fun buildLocaleOverrideJs(lang: String): String = """
        (function(){
          try{Object.defineProperty(navigator,'language',{get:function(){return '$lang';},configurable:true});}catch(e){}
          try{Object.defineProperty(navigator,'languages',{get:function(){return ['$lang','en'];},configurable:true});}catch(e){}
        })();
    """.trimIndent() + "\n"

    internal fun buildDarkModeSyncJs(platform: Platform, enabled: Boolean): String =
        if (enabled) buildDarkModeCss(platform)
        else """
            (function(){
              var old=document.getElementById('zie1shuld-dark');
              if(old) old.remove();
            })();
        """.trimIndent() + "\n"

    private fun buildDarkModeCss(platform: Platform): String {
        val bg = when (platform) {
            Platform.YOUTUBE -> "#0F0F0F"
            Platform.LINKEDIN -> "#1B1F23"
            Platform.REDDIT -> "#0C1014"
            else -> "#000000"
        }
        return """
            (function(){
              if(document.getElementById('zie1shuld-dark')) return;
              var st=document.createElement('style');
              st.id='zie1shuld-dark';
              st.textContent='html,body{background-color:$bg !important;color-scheme:dark !important;}';
              (document.head||document.documentElement||document).appendChild(st);
            })();
        """.trimIndent() + "\n"
    }

    internal fun buildInstagramEarlyCss(r: PlatformWebRules, isKid: Boolean): String {
        val css = mutableListOf<String>()
        // Always strip Instagram's Create (+) and Reels nav tabs so only focused tabs remain
        css += "a[href*=\"/create\"], [aria-label=\"New post\" i], [aria-label=\"Create\" i], svg[aria-label=\"New post\" i], svg[aria-label=\"Create\" i] { display: none !important; }"
        if (r.igBlockReels || isKid) {
            css += "a[href=\"/reels/\"], a[href*=\"/reels/\"], [aria-label=\"Reels\" i], svg[aria-label=\"Reels\" i] { display: none !important; }"
        }
        // Explore Search Mode: hide algorithmic Explore mosaic grid & popular cards while preserving Search input & results
        if (r.igBlockExplore || isKid) {
            css += "html[data-sb-explore-search=\"1\"] main a[href*=\"/p/\"], html[data-sb-explore-search=\"1\"] main a[href*=\"/reel/\"], html[data-sb-explore-search=\"1\"] main a[href*=\"/popular/\"], html[data-sb-explore-search=\"1\"] main article, [data-sb-explore-hidden=\"1\"] { display: none !important; }"
        }
        if (r.igBlockStories) {
            css += "div[role=\"menu\"] canvas, section ul[class] > li div[role=\"button\"] canvas { display: none !important; }"
        }
        if (r.igBlockSaved) {
            css += "a[href*=\"/saved\"] { display: none !important; }"
        }
        if (r.igHideComments) {
            css += "a[href*=\"/comments\"], svg[aria-label=\"Comment\" i], [aria-label=\"Comment\" i], form textarea[placeholder*=\"comment\" i], [data-sb-comment-el=\"1\"] { display: none !important; }"
        }
        if (r.igHideCaptions) {
            css += "[data-sb-caption=\"1\"] { display: none !important; }"
        }
        if (css.isEmpty()) return ""
        val joined = css.joinToString(" ").replace("'", "\\'")
        return """
            (function(){
              var old=document.getElementById('zie1shuld-ig-early');
              if(old) old.remove();
              var st=document.createElement('style');
              st.id='zie1shuld-ig-early';
              st.textContent='$joined';
              (document.head||document.documentElement||document).appendChild(st);
            })();
        """.trimIndent() + "\n"
    }

    internal fun buildInstagramRulesJs(r: PlatformWebRules, isKid: Boolean): String {
        val blockReels = r.igBlockReels || isKid
        val blockExplore = r.igBlockExplore || isKid
        val blockSuggested = r.igBlockSuggested || isKid
        val catchUpWall = r.igCatchUpScrollWall || blockSuggested
        val dmScrollLock = r.igDmScrollLock
        return """
            (function(){
              var S=(function(){var K=Symbol.for('zie1shuld');var c=window[K];if(!c){c=window[K]={};}return c;})();
              S.igCfg = {
                blockReels: $blockReels,
                blockExplore: $blockExplore,
                favoritesOnly: ${r.igFavoritesOnly},
                blockStories: ${r.igBlockStories},
                blockFeed: ${r.igBlockFeed},
                blockSuggested: $blockSuggested,
                blockAds: ${r.igBlockAds},
                blockStoryAds: ${r.igBlockStoryAds},
                hideComments: ${r.igHideComments},
                hideCaptions: ${r.igHideCaptions},
                catchUpWall: $catchUpWall,
                dmScrollLock: $dmScrollLock,
                dmsOnly: ${r.igDmsOnly}
              };

              var AD_WORDS = ['sponsored','paid partnership','publicidad','sponsorisé','anzeige','patrocinado','sponsorizzato','広告','إعلان','مُموَّل'];
              var SUG_WORDS = ['suggested for you','suggested posts','suggested reels','because you watched','reels and short videos','sugerencias para ti','suggestions pour vous','vorschläge für dich','sugerido para você','おすすめ'];
              var CAUGHT_UP_WORDS = ["you're all caught up","you\u2019re all caught up","all caught up","you've seen all new posts","you\u2019ve seen all new posts","estás al día","vous êtes à jour","du bist auf dem neuesten stand","você viu tudo"];

              function normPath(raw){
                return (raw || location.pathname || '/').toLowerCase().replace(/\/+$/, '') || '/';
              }
              function isSharedMediaPath(p){
                return /^\/(reel|reels|p)\/[^\/]+/.test(p);
              }
              function isDmPath(p){
                return p === '/direct' || p.indexOf('/direct/') === 0;
              }
              function pauseAllMedia(){
                try{
                  var vs=document.querySelectorAll('video,audio');
                  for(var i=0;i<vs.length;i++){ try{ vs[i].pause(); vs[i].muted=true; }catch(_){} }
                }catch(_){}
              }

              // Track DM chat origin & shared Reel/Post entry for DM Scroll-Lock
              function syncDmContext(){
                var p = normPath();
                if(isDmPath(p)){
                  S.lastDmChatUrl = location.href;
                  S.lastDmAt = Date.now();
                  if(S.dmShared){
                    S.dmShared = null;
                    try{ window.zie1shuld && window.zie1shuld.setDmViewerState(false, ''); }catch(_){}
                  }
                  return;
                }
                if(S.igCfg.dmScrollLock && isSharedMediaPath(p)){
                  if(!S.dmShared && S.lastDmChatUrl && (Date.now() - (S.lastDmAt || 0) < 60000)){
                    S.dmShared = {
                      initialPath: p,
                      originChatUrl: S.lastDmChatUrl,
                      openedAt: Date.now(),
                      locked: false
                    };
                    try{ window.zie1shuld && window.zie1shuld.setDmViewerState(true, S.dmShared.originChatUrl); }catch(_){}
                  } else if(S.dmShared && S.dmShared.initialPath !== p){
                    // User navigated/swiped onto a DIFFERENT Reel or Post while in DM Scroll-Lock!
                    fireDmScrollLock();
                  }
                } else if(S.dmShared){
                  S.dmShared = null;
                  try{ window.zie1shuld && window.zie1shuld.setDmViewerState(false, ''); }catch(_){}
                }
              }

              function fireDmScrollLock(){
                if(!S.dmShared || S.dmShared.locked) return;
                S.dmShared.locked = true;
                var target = S.dmShared.originChatUrl || 'https://www.instagram.com/direct/inbox/';
                pauseAllMedia();
                try{ window.zie1shuld && window.zie1shuld.triggerDmScrollLock(target); }catch(_){}
              }

              function enforceRoute(){
                syncDmContext();
                var p = normPath();
                if(S.igCfg.dmsOnly && !isDmPath(p) && p.indexOf('/accounts') !== 0){
                  location.replace('https://www.instagram.com/direct/inbox/');
                  return;
                }
                // Favorites chronological feed redirect on bare Home
                if(S.igCfg.favoritesOnly && p === '/' && (location.search || '').indexOf('variant=favorites') === -1){
                  if(!S.igFavRedirectAt || Date.now() - S.igFavRedirectAt > 4000){
                    S.igFavRedirectAt = Date.now();
                    location.replace('https://www.instagram.com/?variant=favorites');
                    return;
                  }
                }
                // Block Reels UNLESS viewing the exact single shared Reel opened from DM Scroll-Lock
                if(S.igCfg.blockReels && (p === '/reels' || p.indexOf('/reels/') === 0 || p.indexOf('/reel/') === 0)){
                  var allowedShared = S.igCfg.dmScrollLock && S.dmShared && !S.dmShared.locked && S.dmShared.initialPath === p;
                  if(!allowedShared){
                    if(S.dmShared && S.dmShared.originChatUrl){
                      fireDmScrollLock();
                    } else {
                      try{window.zie1shuld && window.zie1shuld.onReelBlocked('instagram');}catch(_){}
                      location.replace('https://www.instagram.com/');
                    }
                    return;
                  }
                }
                // Explore Search Mode: keep /explore open as search-only; hide algorithmic grid & popular feeds
                var onExplore = ((p === '/explore' || p.indexOf('/explore/') === 0) && p.indexOf('/explore/people') !== 0)
                  || p === '/popular' || p.indexOf('/popular/') === 0;
                if(S.igCfg.blockExplore && onExplore){
                  document.documentElement.setAttribute('data-sb-explore-search', '1');
                  renderExploreSearchModePlaceholder();
                } else {
                  document.documentElement.removeAttribute('data-sb-explore-search');
                  clearExploreHiddenMarks();
                  var ph = document.getElementById('sb-explore-search-hint');
                  if(ph) ph.remove();
                }
              }

              function clearExploreHiddenMarks(){
                var marked = document.querySelectorAll('[data-sb-explore-hidden="1"]');
                for(var i=0;i<marked.length;i++){
                  marked[i].removeAttribute('data-sb-explore-hidden');
                }
              }

              function renderExploreSearchModePlaceholder(){
                var input = document.querySelector('input[type="search"]:not(#sb-direct-handle-input), input[placeholder*="Search" i]:not(#sb-direct-handle-input), input[aria-label*="Search" i]:not(#sb-direct-handle-input)');
                var hasQuery = input && (input.value || '').trim().length > 0;
                var ph = document.getElementById('sb-explore-search-hint');
                if(hasQuery){
                  clearExploreHiddenMarks();
                  if(ph) ph.style.display = 'none';
                  return;
                }
                var root = document.querySelector('main') || document.querySelector('[role="main"]') || document.querySelector('section') || document.querySelector('[id^="mount_"]') || document.body;
                if(root){
                  // Walk down single-wrapper divs until we hit multiple children (header/search + explore content)
                  var container = root;
                  for(var depth=0; depth<8; depth++){
                    var visKids = [];
                    for(var k=0;k<container.children.length;k++){
                      var c = container.children[k];
                      if(c.id === 'sb-explore-search-hint') continue;
                      if(c.tagName === 'STYLE' || c.tagName === 'SCRIPT' || c.tagName === 'LINK') continue;
                      visKids.push(c);
                    }
                    if(visKids.length === 1 && (!input || visKids[0].contains(input))){
                      container = visKids[0];
                    } else {
                      break;
                    }
                  }
                  for(var j=0;j<container.children.length;j++){
                    var child = container.children[j];
                    if(child.id === 'sb-explore-search-hint' || child.tagName === 'STYLE' || child.tagName === 'SCRIPT') continue;
                    if(input && (child === input || child.contains(input))) continue;
                    // Keep top Instagram header bar (logo / login / search bar) at the top of the viewport
                    var cr = child.getBoundingClientRect();
                    if(child.tagName === 'HEADER' || (cr.height > 0 && cr.top < 72 && cr.height <= 74)) continue;
                    child.setAttribute('data-sb-explore-hidden', '1');
                  }
                }
                // Also hide any leftover popular/trending heading/cards anywhere on /explore or /popular
                var popularMedia = document.querySelectorAll('a[href*="/popular/"], a[href*="/explore/search/"], a[href*="/p/"], a[href*="/reel/"]');
                for(var pm=0; pm<popularMedia.length; pm++){
                  var card = popularMedia[pm].closest('section, article, ul, div');
                  if(card && (!input || !card.contains(input)) && card.id !== 'sb-explore-search-hint'){
                    card.setAttribute('data-sb-explore-hidden', '1');
                  }
                }
                if(!ph){
                  var host = (root && root !== document.body) ? root : document.body;
                  if(!host) return;
                  ph = document.createElement('div');
                  ph.id = 'sb-explore-search-hint';
                  ph.style.cssText = 'position:relative;z-index:20;margin:84px 16px 24px;padding:22px 18px;border-radius:20px;background:#121218;border:1px solid rgba(136,57,239,0.45);text-align:center;color:#d0d4dc;font-family:-apple-system,system-ui,sans-serif;box-shadow:0 12px 32px rgba(0,0,0,0.45);';
                  var quickSearchHtml = input ? ''
                    : '<form id="sb-direct-handle-form" style="margin-top:14px;display:flex;gap:8px;">'
                      + '<input id="sb-direct-handle-input" type="text" placeholder="Jump to @username..." autocapitalize="none" autocomplete="off" style="flex:1;padding:10px 14px;border-radius:12px;border:1px solid rgba(255,255,255,0.16);background:#1b1b24;color:#ffffff;font-size:14px;outline:none;" />'
                      + '<button type="submit" style="padding:10px 16px;border-radius:12px;border:none;background:#8839ef;color:#ffffff;font-size:14px;font-weight:600;">Go</button>'
                      + '</form>';
                  ph.innerHTML = '<div style="font-size:11px;font-weight:700;letter-spacing:0.8px;color:#b983ff;margin-bottom:6px;">SEARCH MODE ACTIVE</div>'
                    + '<div style="font-size:16px;font-weight:700;color:#ffffff;margin-bottom:6px;">Algorithmic Explore hidden</div>'
                    + '<div style="font-size:13px;line-height:1.45;color:#a0a6b3;">'
                    + (input ? 'Use the search bar above to find accounts and friends intentionally.' : 'Sign in to search Instagram accounts, or jump directly to a profile below.')
                    + '</div>' + quickSearchHtml;
                  host.appendChild(ph);
                  var form = document.getElementById('sb-direct-handle-form');
                  if(form){
                    form.addEventListener('submit', function(ev){
                      ev.preventDefault();
                      var box = document.getElementById('sb-direct-handle-input');
                      var handle = (box && box.value || '').trim().replace(/^@+/, '').replace(/[^a-zA-Z0-9._]/g, '');
                      if(handle){ location.href = 'https://www.instagram.com/' + encodeURIComponent(handle) + '/'; }
                    });
                  }
                } else {
                  ph.style.display = 'block';
                }
              }

              function stripRedundantWebChrome(){
                // Hide Reels & Create links/buttons anywhere in IG web navigation while preserving Home, Notifications, DMs & Stories
                var navEls = document.querySelectorAll('a, button, div[role="button"]');
                for(var i=0;i<navEls.length;i++){
                  var el = navEls[i];
                  var aria = (el.getAttribute('aria-label') || '').toLowerCase();
                  var href = (el.getAttribute('href') || '').toLowerCase();
                  if(aria === 'reels' || aria === 'create' || aria === 'new post' || href === '/reels/' || href.indexOf('/create') === 0){
                    el.style.setProperty('display', 'none', 'important');
                  }
                }
                // Hide Instagram's duplicate bottom-docked web tab bar (works even when IG uses plain fixed <div> instead of <nav>)
                var bottomProbes = document.querySelectorAll('a[href="/"], a[href="/explore/"], a[href="/reels/"], svg[aria-label="Home" i], svg[aria-label="Search" i], svg[aria-label="Explore" i], svg[aria-label="Reels" i]');
                for(var p=0;p<bottomProbes.length;p++){
                  var probe = bottomProbes[p];
                  var pr = probe.getBoundingClientRect();
                  if(pr.width <= 0 || pr.height <= 0 || pr.top < window.innerHeight - 108) continue;
                  var cur = probe.parentElement;
                  var candidate = null;
                  for(var step=0; step<8 && cur && cur !== document.body; step++){
                    var cr = cur.getBoundingClientRect();
                    if(cr.height > 110 || cr.top < window.innerHeight - 120) break;
                    if(cr.width >= window.innerWidth * 0.75 && cr.height >= 36 && cr.height <= 105){
                      var cs = window.getComputedStyle(cur);
                      if(cs.position === 'fixed' || cs.position === 'sticky' || cr.bottom >= window.innerHeight - 12){
                        candidate = cur;
                      }
                    }
                    cur = cur.parentElement;
                  }
                  if(candidate){
                    candidate.style.setProperty('display', 'none', 'important');
                  }
                }
              }

              function skipStoryAdsIfNeeded(){
                if(!S.igCfg.blockStoryAds) return;
                var p = normPath();
                if(p.indexOf('/stories') !== 0) return;
                var now = Date.now();
                if(S.lastStorySkipAt && now - S.lastStorySkipAt < 650) return;
                var headerSpans = document.querySelectorAll('section span, header span, div[role="dialog"] span');
                var isAd = false;
                for(var i=0;i<headerSpans.length && i<60;i++){
                  var t = (headerSpans[i].textContent || '').trim().toLowerCase();
                  if(!t || t.length > 26) continue;
                  for(var a=0;a<AD_WORDS.length;a++){
                    if(t === AD_WORDS[a]){ isAd = true; break; }
                  }
                  if(isAd) break;
                }
                if(isAd){
                  S.lastStorySkipAt = now;
                  try{ window.zie1shuld && window.zie1shuld.onBlockingEvent('instagram', 'reel_blocked'); }catch(_){}
                  var v = document.querySelector('video');
                  if(v) try{ v.muted = true; v.pause(); }catch(_){}
                  var nextBtn = document.querySelector('button[aria-label*="Next" i], [role="button"][aria-label*="Next" i]');
                  if(nextBtn){
                    try{ nextBtn.click(); }catch(_){}
                  } else {
                    try{
                      var x = Math.round(window.innerWidth * 0.88);
                      var y = Math.round(window.innerHeight * 0.50);
                      var target = document.elementFromPoint(x, y);
                      if(target) target.dispatchEvent(new MouseEvent('click', {bubbles:true,cancelable:true,clientX:x,clientY:y}));
                    }catch(_){}
                  }
                }
              }

              function applyCommentsAndCaptions(article){
                if(S.igCfg.hideComments){
                  var commentLinks = article.querySelectorAll('a[href*="/comments"], button, div[role="button"], span');
                  for(var c=0;c<commentLinks.length;c++){
                    var el = commentLinks[c];
                    var txt = (el.textContent || '').trim().toLowerCase();
                    if(txt.indexOf('view all ') === 0 && txt.indexOf('comment') !== -1){
                      el.setAttribute('data-sb-comment-el', '1');
                      el.style.setProperty('display', 'none', 'important');
                    } else if(txt === 'add a comment...' || txt === 'add a comment…'){
                      el.setAttribute('data-sb-comment-el', '1');
                      el.style.setProperty('display', 'none', 'important');
                    } else if(el.querySelector && el.querySelector('svg[aria-label="Comment" i]')){
                      el.setAttribute('data-sb-comment-el', '1');
                      el.style.setProperty('display', 'none', 'important');
                    }
                  }
                }
                if(S.igCfg.hideCaptions){
                  var spans = article.querySelectorAll('h1, span[dir="auto"]');
                  for(var s=0;s<spans.length;s++){
                    var sp = spans[s];
                    if(sp.closest('header') || sp.closest('a[role="link"]')) continue;
                    var st = (sp.textContent || '').trim();
                    if(st.length >= 12 && !/^\d[\d,. ]*(likes?|views?|comments?)$/i.test(st)){
                      sp.setAttribute('data-sb-caption', '1');
                      sp.style.setProperty('display', 'none', 'important');
                    }
                  }
                }
              }

              // Strict Anti-Endless-Scroll Boundary at "You're all caught up"
              function enforceCaughtUpWall(){
                var p = normPath();
                if(!S.igCfg.catchUpWall || p !== '/'){
                  S.caughtUpMaxY = null;
                  return;
                }
                var divider = document.querySelector('[data-sb-caughtup="1"]');
                if(!divider){
                  var nodes = document.querySelectorAll('main h2, main h3, main span, main div');
                  for(var i=0;i<nodes.length;i++){
                    var n = nodes[i];
                    if(n.children && n.children.length > 3) continue;
                    var t = (n.textContent || '').trim().toLowerCase();
                    if(!t || t.length > 56) continue;
                    for(var w=0;w<CAUGHT_UP_WORDS.length;w++){
                      if(t === CAUGHT_UP_WORDS[w] || t.indexOf("you're all caught up") !== -1 || t.indexOf("you\u2019re all caught up") !== -1){
                        divider = n.closest('article') || n.parentElement || n;
                        divider.setAttribute('data-sb-caughtup', '1');
                        break;
                      }
                    }
                    if(divider) break;
                  }
                }
                if(!divider) return;

                var dRect = divider.getBoundingClientRect();
                if(dRect.height <= 0) return;
                var dividerDocBottom = dRect.bottom + window.scrollY;

                // Hide every article & Suggested Posts block below the "You're all caught up" boundary
                var articles = document.querySelectorAll('main article');
                for(var a=0;a<articles.length;a++){
                  var art = articles[a];
                  if(art === divider) continue;
                  var aTop = art.getBoundingClientRect().top + window.scrollY;
                  if(aTop >= dividerDocBottom - 16){
                    art.style.setProperty('display', 'none', 'important');
                    art.setAttribute('data-sb-below-wall', '1');
                  }
                }
                // Hide "Suggested Posts" heading below divider
                var sib = divider.nextElementSibling;
                var guard = 0;
                while(sib && guard++ < 30){
                  if(sib.id !== 'sb-caughtup-wall-card'){
                    sib.style.setProperty('display', 'none', 'important');
                  }
                  sib = sib.nextElementSibling;
                }
                if(!document.getElementById('sb-caughtup-wall-card')){
                  var card = document.createElement('div');
                  card.id = 'sb-caughtup-wall-card';
                  card.style.cssText = 'margin:16px 16px 32px;padding:18px 16px;border-radius:20px;background:rgba(136,57,239,0.14);border:1px solid rgba(136,57,239,0.45);text-align:center;color:#ffffff;font-family:-apple-system,system-ui,sans-serif;';
                  card.innerHTML = '<div style="font-size:13px;font-weight:700;color:#b983ff;margin-bottom:4px;">YOU\'RE ALL CAUGHT UP</div>'
                    + '<div style="font-size:13px;color:#d0d4dc;">Suggested Posts are blocked so you stay in control.</div>';
                  divider.insertAdjacentElement('afterend', card);
                }
                var cardEl = document.getElementById('sb-caughtup-wall-card');
                var boundaryBottom = cardEl ? (cardEl.getBoundingClientRect().bottom + window.scrollY) : dividerDocBottom;
                S.caughtUpMaxY = Math.max(0, Math.round(boundaryBottom - window.innerHeight + 36));
                if(window.scrollY > S.caughtUpMaxY + 12){
                  window.scrollTo({ top: S.caughtUpMaxY, behavior: 'smooth' });
                }
              }

              function cleanFeed(){
                enforceRoute();
                stripRedundantWebChrome();
                skipStoryAdsIfNeeded();

                var p = normPath();
                if(S.igCfg.blockFeed && p === '/'){
                  var main = document.querySelector('main');
                  if(main) main.style.setProperty('opacity', '0.02', 'important');
                }
                var articles = document.querySelectorAll('article');
                var L = (S.pickLabels && S.pickLabels()) || {};
                var adL = (L.adLabels || []).concat(AD_WORDS);
                var sugL = (L.suggestedLabels || []).concat(SUG_WORDS);
                for(var i=0;i<articles.length;i++){
                  var a = articles[i];
                  applyCommentsAndCaptions(a);
                  if(a.getAttribute('data-sb-clean')) continue;
                  var txt = (a.textContent || '').toLowerCase();
                  var hide = false;
                  if(S.igCfg.blockAds){
                    for(var j=0;j<adL.length;j++){ if(adL[j] && txt.indexOf(adL[j]) !== -1){ hide = true; break; } }
                  }
                  if(!hide && S.igCfg.blockSuggested && p === '/'){
                    for(var k=0;k<sugL.length;k++){ if(sugL[k] && txt.indexOf(sugL[k]) !== -1){ hide = true; break; } }
                  }
                  if(hide){
                    a.style.setProperty('display', 'none', 'important');
                    a.setAttribute('data-sb-clean', '1');
                  }
                }
                enforceCaughtUpWall();
              }

              // Install gesture & scroll interceptors once
              if(!S.igInterceptorsInstalled){
                S.igInterceptorsInstalled = true;
                var touchStartY = 0;

                // Capture clicks inside /direct/ on shared Reel/Post cards so originChatUrl is guaranteed fresh
                document.addEventListener('click', function(e){
                  var p = normPath();
                  if(isDmPath(p)){
                    S.lastDmChatUrl = location.href;
                    S.lastDmAt = Date.now();
                  }
                }, true);

                window.addEventListener('touchstart', function(e){
                  if(e.touches && e.touches.length > 0){
                    touchStartY = e.touches[0].clientY;
                  }
                }, { passive: true });

                window.addEventListener('touchmove', function(e){
                  if(!e.touches || e.touches.length === 0) return;
                  var dy = touchStartY - e.touches[0].clientY; // positive = swiping up (scrolling down)
                  // 1. DM Scroll-Lock: intercept swipe past shared Reel / Post
                  if(S.igCfg && S.igCfg.dmScrollLock && S.dmShared && !S.dmShared.locked && dy > 44){
                    var p = normPath();
                    if(p.indexOf('/reel') === 0){
                      e.preventDefault();
                      fireDmScrollLock();
                      return;
                    }
                    if(p.indexOf('/p/') === 0){
                      var firstArt = document.querySelector('main article');
                      if(firstArt && firstArt.getBoundingClientRect().bottom <= window.innerHeight + 24){
                        e.preventDefault();
                        fireDmScrollLock();
                        return;
                      }
                    }
                  }
                  // 2. Caught-Up anti-endless-scroll wall: snap back immediately
                  if(S.igCfg && S.igCfg.catchUpWall && S.caughtUpMaxY !== null && S.caughtUpMaxY !== undefined && dy > 10 && window.scrollY >= S.caughtUpMaxY){
                    e.preventDefault();
                    window.scrollTo(0, S.caughtUpMaxY);
                    var now = Date.now();
                    if(!S.lastWallHapticAt || now - S.lastWallHapticAt > 1200){
                      S.lastWallHapticAt = now;
                      try{ window.zie1shuld && window.zie1shuld.onCaughtUpBoundary(); }catch(_){}
                    }
                  }
                }, { passive: false });

                window.addEventListener('wheel', function(e){
                  if(e.deltaY <= 0) return;
                  if(S.igCfg && S.igCfg.dmScrollLock && S.dmShared && !S.dmShared.locked && e.deltaY > 25){
                    var p = normPath();
                    if(p.indexOf('/reel') === 0){
                      e.preventDefault();
                      fireDmScrollLock();
                      return;
                    }
                  }
                  if(S.igCfg && S.igCfg.catchUpWall && S.caughtUpMaxY !== null && S.caughtUpMaxY !== undefined && window.scrollY >= S.caughtUpMaxY){
                    e.preventDefault();
                    window.scrollTo({ top: S.caughtUpMaxY, behavior: 'smooth' });
                  }
                }, { passive: false });

                window.addEventListener('scroll', function(){
                  if(S.igCfg && S.igCfg.catchUpWall && S.caughtUpMaxY !== null && S.caughtUpMaxY !== undefined && window.scrollY > S.caughtUpMaxY + 10){
                    window.scrollTo({ top: S.caughtUpMaxY, behavior: 'smooth' });
                    var now = Date.now();
                    if(!S.lastWallHapticAt || now - S.lastWallHapticAt > 1200){
                      S.lastWallHapticAt = now;
                      try{ window.zie1shuld && window.zie1shuld.onCaughtUpBoundary(); }catch(_){}
                    }
                  }
                  if(S.igCfg && S.igCfg.dmScrollLock && S.dmShared && !S.dmShared.locked){
                    var p = normPath();
                    if(p.indexOf('/reel') === 0 && window.scrollY > 56){
                      fireDmScrollLock();
                    } else if(p.indexOf('/p/') === 0){
                      var firstArt = document.querySelector('main article');
                      if(firstArt){
                        var limitY = (firstArt.getBoundingClientRect().bottom + window.scrollY) - window.innerHeight + 90;
                        if(limitY > 0 && window.scrollY > limitY){
                          fireDmScrollLock();
                        }
                      }
                    }
                  }
                }, { passive: true });

                // Hook SPA pushState/replaceState/popstate for instant route enforcement & DM transition detection
                var _ps = history.pushState;
                var _rs = history.replaceState;
                history.pushState = function(){ var r = _ps.apply(this, arguments); setTimeout(enforceRoute, 30); return r; };
                history.replaceState = function(){ var r = _rs.apply(this, arguments); setTimeout(enforceRoute, 30); return r; };
                window.addEventListener('popstate', function(){ setTimeout(enforceRoute, 30); });
              }

              cleanFeed();
              if(!S.igLoop){ S.igLoop = setInterval(cleanFeed, 550); }
            })();
        """.trimIndent() + "\n"
    }

    private fun buildInstagramSessionBannerJs(labelsJson: String): String = """
        (function(){
          var S=(function(){var K=Symbol.for('zie1shuld');var c=window[K];if(!c){c=window[K]={};}return c;})();
          if(S.igBanner) return;
          S.igBanner = true;
          var counted = new WeakMap();
          var labels = Object.values($labelsJson);
          function isAdLabel(t){return labels.some(function(l){return l.adLabels && l.adLabels.includes(t);});}
          function isSugLabel(t){return labels.some(function(l){return l.suggestedLabels && l.suggestedLabels.includes(t);});}
          function classify(a){
            var spans=a.getElementsByTagName('span');
            for(var i=0;i<spans.length;i++){
              var t=(spans[i].textContent||'').trim().toLowerCase();
              if(isAdLabel(t)) return 'ad';
              if(isSugLabel(t)) return 'suggested';
            }
            return 'post';
          }
          function scan(){
            if(location.pathname!=='/' && location.pathname!=='') return;
            var arts=document.querySelectorAll('article');
            for(var i=0;i<arts.length;i++){
              var a=arts[i];
              var r=a.getBoundingClientRect();
              if(r.height<=0 || r.bottom<0 || r.top>innerHeight) continue;
              if(counted.has(a)) continue;
              var kind=classify(a);
              counted.set(a,kind);
              try{window.zie1shuld && window.zie1shuld.bannerEvent(JSON.stringify({type:'count',kind:kind,previousKind:''}));}catch(_){}
            }
          }
          scan();
          S.bannerInt = setInterval(scan, 1000);
        })();
    """.trimIndent() + "\n"

    private fun buildYouTubeRulesJs(r: PlatformWebRules, isKid: Boolean): String {
        val blockShorts = r.ytBlockShorts || isKid
        val blockRecs = r.ytBlockRecommendations || r.ytSearchOnly || isKid
        val blockAds = r.ytBlockAds
        return """
            (function(){
              var S=(function(){var K=Symbol.for('zie1shuld');var c=window[K];if(!c){c=window[K]={};}return c;})();
              S.ytCfg = { blockShorts: $blockShorts, blockRecs: $blockRecs, blockAds: $blockAds };
              var css=[];
              if($blockShorts){
                css.push('ytm-reel-shelf-renderer, ytm-shorts-lockup-view-model, ytm-pivot-bar-item-renderer[tab-identifier="FEshorts"], a[href*="/shorts"]{display:none!important;}');
              }
              if($blockRecs){
                css.push('ytm-item-section-renderer[section-identifier="related-items"], ytm-browse[page-subtype="home"] ytm-rich-grid-renderer{display:none!important;}');
              }
              if($blockAds){
                css.push('ytm-promoted-sparkles-web-renderer, ytm-ad-slot-renderer, .ad-showing .video-ads{display:none!important;}');
              }
              var old=document.getElementById('zie1shuld-yt-css');
              if(old) old.remove();
              var st=document.createElement('style');
              st.id='zie1shuld-yt-css';
              st.textContent=css.join(' ');
              (document.head||document.documentElement).appendChild(st);

              function enforceYt(){
                if($blockShorts && location.pathname.indexOf('/shorts')===0){
                  try{window.zie1shuld && window.zie1shuld.onReelBlocked('youtube');}catch(_){}
                  location.replace('https://m.youtube.com/');
                  return;
                }
                if($blockAds){
                  var skip=document.querySelector('.ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern');
                  if(skip) try{skip.click();}catch(_){}
                  var ad=document.querySelector('.ad-showing video');
                  if(ad && isFinite(ad.duration) && ad.duration>0){
                    try{ad.currentTime=ad.duration;ad.muted=true;}catch(_){}
                  }
                }
              }
              enforceYt();
              if(!S.ytLoop){ S.ytLoop=setInterval(enforceYt, 600); }
            })();
        """.trimIndent() + "\n"
    }

    internal fun buildFacebookEarlyCss(r: PlatformWebRules, isKid: Boolean): String {
        val css = mutableListOf<String>()
        val blockReels = r.fbBlockReels || isKid
        val blockExplore = r.fbBlockExplore || isKid
        val blockSuggested = r.fbBlockSuggested || isKid

        // Always strip Create (+) composer buttons and native app-install nags/modals
        css += "a[href*=\"/composer\"], [aria-label=\"Create post\" i], [aria-label=\"Create\" i], [aria-label=\"New post\" i] { display: none !important; }"
        css += "a[href*=\"apps.apple.com\" i], a[href*=\"itunes.apple.com\" i], a[href*=\"play.google.com\" i], a[href*=\"fb://\" i], #mobile_login_bar, [data-sigil*=\"app-install\"], [data-sigil=\"app_banner\"], [data-sb-fb-upsell=\"1\"] { display: none !important; }"
        css += "[role=\"dialog\"]:has(a[href*=\"play.google.com\"]), [role=\"dialog\"]:has(a[href*=\"apps.apple.com\"]), div[aria-modal=\"true\"]:has(a[href*=\"play.google.com\"]), div[aria-modal=\"true\"]:has(a[href*=\"apps.apple.com\"]) { display: none !important; }"

        // Hide Facebook's duplicate bottom-docked web tab bar when SocialBlock handles navigation
        css += "[data-sb-fb-dup-nav=\"1\"] { display: none !important; }"

        // Scoped nav-tab hiding (restricted strictly to navigation tabs/bars so post content is never touched)
        if (r.fbHideHome) {
            css += "[role=\"tab\"][aria-label*=\"Home\" i], [role=\"tablist\"] a[href=\"/\"], nav a[href=\"/\"], [role=\"navigation\"] a[href=\"/\"], [role=\"tablist\"] a[href=\"/home.php\"], nav a[href=\"/home.php\"], [role=\"navigation\"] a[href=\"/home.php\"] { display: none !important; }"
        }
        if (r.fbHidePeople) {
            css += "[role=\"tab\"][aria-label*=\"Friends\" i], [role=\"tablist\"] a[href*=\"/friends\"], nav a[href*=\"/friends\"], [role=\"navigation\"] a[href*=\"/friends\"] { display: none !important; }"
        }
        if (r.fbHideMessenger) {
            css += "[role=\"tab\"][aria-label*=\"Messenger\" i], [role=\"tab\"][aria-label*=\"Messages\" i], [role=\"tablist\"] a[href*=\"/messages\"], nav a[href*=\"/messages\"], [role=\"navigation\"] a[href*=\"/messages\"] { display: none !important; }"
        }
        if (r.fbHideNotifications) {
            css += "[role=\"tab\"][aria-label*=\"Notifications\" i], [role=\"tablist\"] a[href*=\"/notifications\"], nav a[href*=\"/notifications\"], [role=\"navigation\"] a[href*=\"/notifications\"] { display: none !important; }"
        }
        if (r.fbHideMarketplace) {
            css += "[role=\"tab\"][aria-label*=\"Marketplace\" i], [role=\"tablist\"] a[href*=\"/marketplace\"], nav a[href*=\"/marketplace\"], [role=\"navigation\"] a[href*=\"/marketplace\"] { display: none !important; }"
        }

        // Attribute-driven live-reversible blocking rules (toggling OFF restores elements immediately)
        if (blockReels) {
            css += "html:not([data-sb-fb-dm=\"1\"]) a[href*=\"/reel/\"], html:not([data-sb-fb-dm=\"1\"]) a[href*=\"/reels\"], html:not([data-sb-fb-dm=\"1\"]) a[href*=\"/watch\"], [role=\"tab\"][aria-label*=\"reels\" i], [role=\"tab\"][aria-label*=\"watch\" i], [role=\"tab\"][aria-label*=\"video\" i], [aria-label=\"Reels\" i], [aria-label=\"Reels and short videos\" i], [data-sigil*=\"reel\" i], [data-sb-fb-reel=\"1\"] { display: none !important; }"
            css += "html[data-sb-fb-reel-blank=\"1\"] body { opacity: 0 !important; pointer-events: none !important; }"
        }
        if (blockExplore) {
            css += "html[data-sb-fb-explore-search=\"1\"] a[href*=\"/watch\"], html[data-sb-fb-explore-search=\"1\"] a[href*=\"/reel\"], html[data-sb-fb-explore-search=\"1\"] a[href*=\"/gaming\"], [data-sb-fb-explore-hidden=\"1\"] { display: none !important; }"
        }
        if (r.fbBlockAds) {
            css += "[data-sb-fb-ad=\"1\"] { display: none !important; }"
        }
        if (blockSuggested) {
            css += "[data-sb-fb-suggested=\"1\"] { display: none !important; }"
        }
        if (r.fbCatchUpScrollWall) {
            css += "[data-sb-fb-below-wall=\"1\"] { display: none !important; }"
        }
        if (r.fbBlockStories) {
            css += "#stories_tray, [data-sigil*=\"story-tray\"], [aria-label*=\"Stories\" i][role=\"region\"], [data-sb-fb-stories=\"1\"] { display: none !important; }"
        }

        val joined = css.joinToString(" ").replace("'", "\\'")
        return """
            (function(){
              var old=document.getElementById('zie1shuld-fb-early');
              if(old) old.remove();
              var st=document.createElement('style');
              st.id='zie1shuld-fb-early';
              st.textContent='$joined';
              (document.head||document.documentElement||document).appendChild(st);
            })();
        """.trimIndent() + "\n"
    }

    /**
     * Installed at document-start (BEFORE Facebook's Bloks/React bundle parses or caches history methods)
     * so auto-fired `replaceState`/`pushState` calls to `/reel/...referral_source=native_in_feed_unit`
     * are swallowed silently before they can ever trigger a reload loop.
     */
    internal fun buildFacebookEarlyHistoryGuard(r: PlatformWebRules, isKid: Boolean): String {
        val blockReels = r.fbBlockReels || isKid
        return """
            (function(){
              var S=(function(){var K=Symbol.for('zie1shuld');var c=window[K];if(!c){c=window[K]={};}return c;})();
              if(!S.fbCfg) S.fbCfg = { blockReels: $blockReels, dmScrollLock: ${r.fbDmScrollLock}, dmsOnly: ${r.fbDmsOnly}, marketplaceMode: ${!r.fbDmsOnly && r.fbMarketplaceMode} };
              if(S.fbEarlyHistoryGuarded) return;
              S.fbEarlyHistoryGuarded = true;
              function _sbEarlySwallow(url){
                if(!url) return false;
                var raw = String(url).toLowerCase();
                var cfg = S.fbCfg || {};
                if(cfg.blockReels){
                  if((raw.indexOf('/reel') !== -1 || raw.indexOf('/watch') !== -1) &&
                     (raw.indexOf('referral_source=native_in_feed_unit') !== -1 || raw.indexOf('in_feed_unit') !== -1)){
                    return true;
                  }
                  var curP = (location.pathname || '/').toLowerCase();
                  var inDm = curP === '/messages' || curP.indexOf('/messages/') === 0 || curP.indexOf('/t/') === 0 || curP.indexOf('/messenger') === 0;
                  var recentDm = cfg.dmScrollLock && S.fbLastDmChatUrl && (Date.now() - (S.fbLastDmAt || 0) < 60000);
                  if(!inDm && !recentDm && (raw.indexOf('/reel/') !== -1 || raw.indexOf('/reels') !== -1 || raw.indexOf('/watch') !== -1 || raw.indexOf('fb_shorts_tab') !== -1 || raw.indexOf('in_reels_tab_context=true') !== -1)){
                    return true;
                  }
                }
                return false;
              }
              try{
                var _ep = history.pushState;
                var _er = history.replaceState;
                history.pushState = function(){
                  if(_sbEarlySwallow(arguments[2])) return;
                  return _ep.apply(this, arguments);
                };
                history.replaceState = function(){
                  if(_sbEarlySwallow(arguments[2])) return;
                  return _er.apply(this, arguments);
                };
              }catch(_){}
            })();
        """.trimIndent() + "\n"
    }

    internal fun buildFacebookRulesJs(r: PlatformWebRules, isKid: Boolean): String {
        val blockReels = r.fbBlockReels || isKid
        val blockExplore = r.fbBlockExplore || isKid
        val blockSuggested = r.fbBlockSuggested || isKid
        val catchUpWall = r.fbCatchUpScrollWall
        val dmScrollLock = r.fbDmScrollLock
        // Enforce deterministic precedence for mutually exclusive modes in case legacy prefs had >1 enabled
        val dmsOnly = r.fbDmsOnly
        val marketplaceMode = !dmsOnly && r.fbMarketplaceMode
        val hideHome = !dmsOnly && !marketplaceMode && r.fbHideHome
        return """
            (function(){
              var S=(function(){var K=Symbol.for('zie1shuld');var c=window[K];if(!c){c=window[K]={};}return c;})();
              S.fbCfg = {
                blockReels: $blockReels,
                blockExplore: $blockExplore,
                blockSuggested: $blockSuggested,
                blockAds: ${r.fbBlockAds},
                catchUpWall: $catchUpWall,
                dmScrollLock: $dmScrollLock,
                blockStories: ${r.fbBlockStories},
                dmsOnly: $dmsOnly,
                marketplaceMode: $marketplaceMode,
                sessionBanner: ${r.fbSessionBannerEnabled},
                hideHome: $hideHome,
                hidePeople: ${r.fbHidePeople},
                hideMessenger: ${r.fbHideMessenger},
                hideNotifications: ${r.fbHideNotifications},
                hideMarketplace: ${r.fbHideMarketplace}
              };

              // Reset native post/shield counter ONCE per fresh document load (prevents 27 -> 54 -> 81 accumulation)
              if(!S.fbSessionResetDone){
                S.fbSessionResetDone = true;
                try{ window.zie1shuld && window.zie1shuld.bannerEvent(JSON.stringify({type:'reset'})); }catch(_){}
              }

              var AD_WORDS = ['sponsored','paid partnership','ad ·','ad \u00b7','publicidad','sponsorisé','anzeige','patrocinado','sponsorizzato','広告','إعلان','مُموَّل'];
              var SUG_WORDS = ['suggested for you','suggested posts','suggested reels','reels and short videos','people you may know','because you watched','sugerencias para ti','suggestions pour vous','vorschläge für dich','sugerido para você','おすすめ'];
              var CAUGHT_UP_WORDS = ["you're all caught up","you\u2019re all caught up","all caught up","no more posts","you've seen all new posts","you\u2019ve seen all new posts","estás al día","vous êtes à jour","du bist auf dem neuesten stand","você viu tudo"];
              var APP_CTA = ['open app','use app','get the app','use the app','open in app','continue in app','open in facebook'];

              function normPath(raw){
                var src = raw;
                if(src && (src.indexOf('http://') === 0 || src.indexOf('https://') === 0)){
                  try{ src = new URL(src, location.origin).pathname; }catch(_){}
                } else if(src && src.indexOf('?') !== -1){
                  src = src.split('?')[0];
                }
                return (src || location.pathname || '/').toLowerCase().replace(/\/+$/, '') || '/';
              }
              function isHomePath(p){
                return p === '/' || p === '/home.php' || p === '/home';
              }
              function isAuthPath(p){
                return p.indexOf('/login') === 0 || p.indexOf('/checkpoint') === 0 || p.indexOf('/recover') === 0 || p.indexOf('/reg') === 0 || p.indexOf('/two_step') === 0 || p.indexOf('/cookie') === 0;
              }
              function isDmPath(p){
                return p === '/messages' || p.indexOf('/messages/') === 0 || p.indexOf('/t/') === 0 || p.indexOf('/messenger') === 0;
              }
              function isReelOrWatchUrl(urlOrPath){
                var raw = String(urlOrPath || '').toLowerCase();
                var p = normPath(raw);
                return p === '/reels' || p.indexOf('/reels/') === 0 || p.indexOf('/reel/') === 0 ||
                  p === '/watch' || p.indexOf('/watch/') === 0 ||
                  raw.indexOf('fb_shorts_tab') !== -1 || raw.indexOf('in_reels_tab_context=true') !== -1;
              }
              function isAutoInjectedFeedReelNav(url){
                var raw = String(url || '').toLowerCase();
                return (raw.indexOf('/reel') !== -1 || raw.indexOf('/watch') !== -1) &&
                  (raw.indexOf('referral_source=native_in_feed_unit') !== -1 || raw.indexOf('in_feed_unit') !== -1);
              }
              function isSharedMediaUrl(p, search){
                var s = (search || location.search || '').toLowerCase();
                if(/^\/(reel|reels)\/[^\/]+/.test(p)) return true;
                if(/^\/share\/(r|v|p)\/[^\/]+/.test(p)) return true;
                if(p === '/watch' && s.indexOf('v=') !== -1) return true;
                if(/^\/watch\/[^\/]+/.test(p)) return true;
                if(p === '/story.php' || p === '/permalink.php' || p.indexOf('/posts/') !== -1 || p.indexOf('/photo') === 0) return true;
                return false;
              }
              function mediaKey(p, search){
                return p + (search || location.search || '').split('#')[0];
              }
              function pauseAllMedia(){
                try{
                  var vs = document.querySelectorAll('video,audio');
                  for(var i=0;i<vs.length;i++){ try{ vs[i].pause(); vs[i].muted = true; }catch(_){} }
                }catch(_){}
              }

              // Hard sessionStorage circuit breaker: makes infinite reload loops mathematically impossible
              function safeFbRedirect(targetUrl){
                try{
                  var targetPath = normPath(targetUrl);
                  if(normPath() === targetPath) return false;
                  var now = Date.now();
                  var key = 'sb_fb_redir_v1';
                  var arr = [];
                  try{ arr = JSON.parse(sessionStorage.getItem(key) || '[]'); }catch(_){ arr = []; }
                  arr = arr.filter(function(t){ return typeof t === 'number' && (now - t) < 8000; });
                  if(arr.length >= 2){
                    return false;
                  }
                  arr.push(now);
                  try{ sessionStorage.setItem(key, JSON.stringify(arr)); }catch(_){}
                  location.replace(targetUrl);
                  return true;
                }catch(_){
                  return false;
                }
              }

              // Track Messenger/DM origin & shared Reel/Video/Post entry for DM Scroll-Lock
              function syncFbDmContext(){
                var p = normPath();
                if(isDmPath(p)){
                  document.documentElement.setAttribute('data-sb-fb-dm', '1');
                  S.fbLastDmChatUrl = location.href;
                  S.fbLastDmAt = Date.now();
                  if(S.fbDmShared){
                    S.fbDmShared = null;
                    try{ window.zie1shuld && window.zie1shuld.setDmViewerState(false, ''); }catch(_){}
                  }
                  return;
                }
                document.documentElement.removeAttribute('data-sb-fb-dm');
                var key = mediaKey(p, location.search);
                if(S.fbCfg.dmScrollLock && isSharedMediaUrl(p, location.search)){
                  if(!S.fbDmShared && S.fbLastDmChatUrl && (Date.now() - (S.fbLastDmAt || 0) < 60000)){
                    S.fbDmShared = {
                      initialKey: key,
                      originChatUrl: S.fbLastDmChatUrl,
                      openedAt: Date.now(),
                      locked: false
                    };
                    try{ window.zie1shuld && window.zie1shuld.setDmViewerState(true, S.fbDmShared.originChatUrl); }catch(_){}
                  } else if(S.fbDmShared && S.fbDmShared.initialKey !== key){
                    fireFbDmScrollLock();
                  }
                } else if(S.fbDmShared){
                  S.fbDmShared = null;
                  try{ window.zie1shuld && window.zie1shuld.setDmViewerState(false, ''); }catch(_){}
                }
              }

              function fireFbDmScrollLock(){
                if(!S.fbDmShared || S.fbDmShared.locked) return;
                S.fbDmShared.locked = true;
                var target = S.fbDmShared.originChatUrl || 'https://m.facebook.com/messages/';
                pauseAllMedia();
                try{ window.zie1shuld && window.zie1shuld.triggerDmScrollLock(target); }catch(_){}
              }

              function clearExploreHiddenMarks(){
                var marked = document.querySelectorAll('[data-sb-fb-explore-hidden="1"]');
                for(var i=0;i<marked.length;i++){
                  marked[i].removeAttribute('data-sb-fb-explore-hidden');
                }
              }

              function renderFbExploreSearchMode(){
                var input = document.querySelector('input[type="search"]:not(#sb-fb-direct-input), input[name="q"]:not(#sb-fb-direct-input), input[placeholder*="Search" i]:not(#sb-fb-direct-input), input[aria-label*="Search" i]:not(#sb-fb-direct-input)');
                var hasQuery = (input && (input.value || '').trim().length > 0) || (location.search || '').toLowerCase().indexOf('q=') !== -1;
                var ph = document.getElementById('sb-fb-explore-search-hint');
                if(hasQuery){
                  clearExploreHiddenMarks();
                  if(ph) ph.style.display = 'none';
                  return;
                }
                var root = document.querySelector('main') || document.querySelector('[role="main"]') || document.querySelector('#root') || document.body;
                if(root){
                  var container = root;
                  for(var depth=0; depth<8; depth++){
                    var visKids = [];
                    for(var k=0;k<container.children.length;k++){
                      var c = container.children[k];
                      if(c.id === 'sb-fb-explore-search-hint') continue;
                      if(c.tagName === 'STYLE' || c.tagName === 'SCRIPT' || c.tagName === 'LINK') continue;
                      visKids.push(c);
                    }
                    if(visKids.length === 1 && (!input || visKids[0].contains(input))){
                      container = visKids[0];
                    } else {
                      break;
                    }
                  }
                  for(var j=0;j<container.children.length;j++){
                    var child = container.children[j];
                    if(child.id === 'sb-fb-explore-search-hint' || child.tagName === 'STYLE' || child.tagName === 'SCRIPT') continue;
                    if(input && (child === input || child.contains(input))) continue;
                    var cr = child.getBoundingClientRect();
                    if(child.tagName === 'HEADER' || (cr.height > 0 && cr.top < 78 && cr.height <= 82)) continue;
                    child.setAttribute('data-sb-fb-explore-hidden', '1');
                  }
                }
                if(!ph){
                  var host = (root && root !== document.body) ? root : document.body;
                  if(!host) return;
                  ph = document.createElement('div');
                  ph.id = 'sb-fb-explore-search-hint';
                  ph.style.cssText = 'position:relative;z-index:20;margin:84px 16px 24px;padding:22px 18px;border-radius:20px;background:#121218;border:1px solid rgba(136,57,239,0.45);text-align:center;color:#d0d4dc;font-family:-apple-system,system-ui,sans-serif;box-shadow:0 12px 32px rgba(0,0,0,0.45);';
                  var quickSearchHtml = input ? ''
                    : '<form id="sb-fb-direct-form" style="margin-top:14px;display:flex;gap:8px;">'
                      + '<input id="sb-fb-direct-input" type="text" placeholder="Search friends or pages..." autocapitalize="none" autocomplete="off" style="flex:1;padding:10px 14px;border-radius:12px;border:1px solid rgba(255,255,255,0.16);background:#1b1b24;color:#ffffff;font-size:14px;outline:none;" />'
                      + '<button type="submit" style="padding:10px 16px;border-radius:12px;border:none;background:#8839ef;color:#ffffff;font-size:14px;font-weight:600;">Go</button>'
                      + '</form>';
                  ph.innerHTML = '<div style="font-size:11px;font-weight:700;letter-spacing:0.8px;color:#b983ff;margin-bottom:6px;">SEARCH MODE ACTIVE</div>'
                    + '<div style="font-size:16px;font-weight:700;color:#ffffff;margin-bottom:6px;">Algorithmic Explore &amp; Watch hidden</div>'
                    + '<div style="font-size:13px;line-height:1.45;color:#a0a6b3;">'
                    + (input ? 'Use the search bar above to find friends, groups, and pages intentionally.' : 'Search directly below or sign in to look up people and pages without algorithmic feeds.')
                    + '</div>' + quickSearchHtml;
                  host.appendChild(ph);
                  var form = document.getElementById('sb-fb-direct-form');
                  if(form){
                    form.addEventListener('submit', function(ev){
                      ev.preventDefault();
                      var box = document.getElementById('sb-fb-direct-input');
                      var q = (box && box.value || '').trim();
                      if(q){ location.href = 'https://m.facebook.com/search/top/?q=' + encodeURIComponent(q); }
                    });
                  }
                } else {
                  ph.style.display = 'block';
                }
              }

              function enforceFbRoute(){
                syncFbDmContext();
                var p = normPath();
                if(isAuthPath(p)){
                  document.documentElement.removeAttribute('data-sb-fb-reel-blank');
                  return;
                }

                if(S.fbCfg.dmsOnly && !isDmPath(p)){
                  safeFbRedirect('https://m.facebook.com/messages/');
                  return;
                }
                if(S.fbCfg.marketplaceMode && p.indexOf('/marketplace') !== 0 && !isDmPath(p) && p.indexOf('/item/') !== 0 && p.indexOf('/commerce/') !== 0 && p.indexOf('/menu') !== 0 && p.indexOf('/bookmarks') !== 0 && p.indexOf('/settings') !== 0 && p.indexOf('/search') !== 0 && p.indexOf('/profile.php') !== 0){
                  safeFbRedirect('https://m.facebook.com/marketplace/');
                  return;
                }
                if(S.fbCfg.hideHome && isHomePath(p)){
                  safeFbRedirect('https://m.facebook.com/notifications/');
                  return;
                }

                // Block Reels & Watch feeds UNLESS viewing the exact single shared item opened from Messages DM Scroll-Lock
                if(S.fbCfg.blockReels && isReelOrWatchUrl(location.href)){
                  var allowedShared = S.fbCfg.dmScrollLock && S.fbDmShared && !S.fbDmShared.locked && S.fbDmShared.initialKey === mediaKey(p, location.search);
                  if(!allowedShared){
                    if(S.fbDmShared && S.fbDmShared.originChatUrl){
                      fireFbDmScrollLock();
                    } else {
                      pauseAllMedia();
                      document.documentElement.setAttribute('data-sb-fb-reel-blank', '1');
                      try{ window.zie1shuld && window.zie1shuld.onReelBlocked('facebook'); }catch(_){}
                      safeFbRedirect('https://m.facebook.com/');
                    }
                    return;
                  }
                }
                document.documentElement.removeAttribute('data-sb-fb-reel-blank');

                // Explore Search Mode: hide algorithmic Explore / discovery / gaming feeds while keeping Search active
                var onSearchOrExplore = p === '/search' || p.indexOf('/search/') === 0 || p === '/explore' || p.indexOf('/explore/') === 0 || p === '/discover' || p.indexOf('/discover/') === 0 || p === '/gaming' || p.indexOf('/gaming/') === 0;
                if(S.fbCfg.blockExplore && onSearchOrExplore){
                  document.documentElement.setAttribute('data-sb-fb-explore-search', '1');
                  renderFbExploreSearchMode();
                } else {
                  document.documentElement.removeAttribute('data-sb-fb-explore-search');
                  clearExploreHiddenMarks();
                  var ph = document.getElementById('sb-fb-explore-search-hint');
                  if(ph) ph.remove();
                }
              }

              function stripFbChrome(){
                // Rewrite native app/messenger deep links to stay inside web Messenger
                var links = document.querySelectorAll('a[href]');
                for(var l=0;l<links.length;l++){
                  var h = links[l].getAttribute('href') || '';
                  if(h.indexOf('fb://') === 0 || h.indexOf('fb-messenger://') === 0 || h.indexOf('facebook://') === 0 || h.indexOf('messenger://') === 0 || h.indexOf('://m.me/') !== -1 || (h.indexOf('messenger.com') !== -1 && h.indexOf('/messages') === -1)){
                    links[l].setAttribute('href', '/messages/');
                    links[l].removeAttribute('target');
                  }
                }
                // Hide "Open app" / "Use app" / "Get Facebook for Android..." nag buttons & modals via CSS attribute
                var btns = document.querySelectorAll('button, div[role="button"], a, [role="link"]');
                for(var b=0;b<btns.length;b++){
                  var bt = (btns[b].textContent || '').trim().toLowerCase();
                  if(!bt || bt.length > 60) continue;
                  if(APP_CTA.indexOf(bt) !== -1 || bt.indexOf('get facebook for') === 0 || bt.indexOf('get the facebook app') === 0 || bt.indexOf('open the facebook app') === 0){
                    var box = btns[b].closest('[role="dialog"], [data-sigil="MBottomSheet"], [aria-modal="true"]');
                    if(!box && bt.indexOf('get facebook for') === 0){
                      var curRow = btns[b];
                      for(var hop=0; hop<5 && curRow && curRow.parentElement && curRow.parentElement !== document.body; hop++){
                        var pr = curRow.parentElement.getBoundingClientRect();
                        if(pr.height > 0 && pr.height <= 72 && pr.top < 120){
                          curRow = curRow.parentElement;
                        } else {
                          break;
                        }
                      }
                      box = curRow;
                    }
                    if(!box) box = btns[b];
                    if(box && box !== document.body) box.setAttribute('data-sb-fb-upsell', '1');
                  }
                }
                // Tag Reels/Video/Watch nav controls via reversible data-sb-fb-reel attribute (never stuck inline styles)
                var navs = document.querySelectorAll('[role="tab"], [role="tablist"] a, nav a, [role="navigation"] a');
                var onDm = isDmPath(normPath());
                for(var n=0;n<navs.length;n++){
                  var ne = navs[n];
                  var aria = (ne.getAttribute('aria-label') || '').toLowerCase();
                  var href = (ne.getAttribute('href') || '').toLowerCase();
                  var isReelTab = aria === 'reels' || aria === 'video' || aria === 'watch' || aria.indexOf('reels,') === 0 || aria.indexOf('video,') === 0 || href.indexOf('/reel') !== -1 || href.indexOf('/watch') !== -1;
                  if(isReelTab && !onDm){
                    ne.setAttribute('data-sb-fb-reel', '1');
                  } else if(ne.getAttribute('data-sb-fb-reel') === '1' && !isReelTab){
                    ne.removeAttribute('data-sb-fb-reel');
                  }
                }
                // Hide Facebook's duplicate bottom-docked web tab bar safely (never hides chat inputs or headers)
                if(!onDm){
                  var bottomProbes = document.querySelectorAll('[role="tab"], a[href="/"], a[href="/home.php"], a[href*="/notifications"], a[href*="/friends"]');
                  for(var bp=0;bp<bottomProbes.length;bp++){
                    var pr = bottomProbes[bp].getBoundingClientRect();
                    if(pr.width <= 0 || pr.height <= 0 || pr.top < window.innerHeight - 108) continue;
                    var cur = bottomProbes[bp].parentElement;
                    var cand = null;
                    for(var step=0; step<8 && cur && cur !== document.body; step++){
                      var cr = cur.getBoundingClientRect();
                      if(cr.height > 105 || cr.top < window.innerHeight - 115) break;
                      if(cr.width >= window.innerWidth * 0.75 && cr.height >= 36 && cr.height <= 100){
                        if(cur.querySelector('input, textarea, [contenteditable="true"]')) break;
                        var cs = window.getComputedStyle(cur);
                        if(cs.position === 'fixed' || cs.position === 'sticky' || cr.bottom >= window.innerHeight - 12){
                          cand = cur;
                        }
                      }
                      cur = cur.parentElement;
                    }
                    if(cand) cand.setAttribute('data-sb-fb-dup-nav', '1');
                  }
                }
              }

              // Fail-safe single-post card guard (NEVER matches body, #root, [role="feed"], or multi-post wrappers)
              function isSafeSinglePostCard(el){
                if(!el || el === document.body || el === document.documentElement) return false;
                if(el.id === 'root' || el.id === 'm_newsfeed_stream' || el.id === 'sb-fb-caughtup-wall-card') return false;
                var tag = (el.tagName || '').toUpperCase();
                if(tag === 'MAIN' || tag === 'HEADER' || tag === 'NAV' || tag === 'FOOTER') return false;
                var role = (el.getAttribute && el.getAttribute('role') || '').toLowerCase();
                if(role === 'feed' || role === 'main' || role === 'banner' || role === 'navigation' || role === 'tablist') return false;
                if(el.querySelector && el.querySelector('[role="feed"], #m_newsfeed_stream')) return false;
                var r = el.getBoundingClientRect();
                var maxCardH = Math.max(1250, Math.round(window.innerHeight * 1.45));
                if(r.width < 220 || r.height < 120 || r.height > maxCardH) return false;
                if(el.querySelectorAll && el.querySelectorAll('article').length > 1) return false;
                return true;
              }

              function findSafeFeedCards(){
                var raw = [];
                var feeds = document.querySelectorAll('[role="feed"]');
                if(feeds.length > 0){
                  for(var f=0; f<feeds.length; f++){
                    var kids = feeds[f].children;
                    for(var k=0; k<kids.length; k++){
                      if(isSafeSinglePostCard(kids[k])) raw.push(kids[k]);
                    }
                  }
                }
                if(raw.length === 0){
                  var articles = document.querySelectorAll('article, [data-tracking-duration-id]');
                  for(var i=0; i<articles.length; i++){
                    if(isSafeSinglePostCard(articles[i])) raw.push(articles[i]);
                  }
                }
                // Deduplicate ancestors: if candidate A wraps candidate B, keep only the leaf-most post card B
                var out = [];
                for(var a=0; a<raw.length; a++){
                  var wrapsAnother = false;
                  for(var b=0; b<raw.length; b++){
                    if(a !== b && raw[a].contains(raw[b])){
                      wrapsAnother = true;
                      break;
                    }
                  }
                  if(!wrapsAnother) out.push(raw[a]);
                }
                return out;
              }

              // Safe height-jump walker for inline Home feed Reels shelves (never collapses outer feed wrapper)
              function markInlineReelsCards(){
                if(!S.fbCfg.blockReels || isDmPath(normPath())) return;
                var anchors = document.querySelectorAll('a[href*="/reel/"], a[href*="/reels/"], [aria-label*="View reel" i], [aria-label*="reel video" i]');
                for(var i=0; i<anchors.length; i++){
                  var el = anchors[i];
                  if(el.closest('[data-sb-fb-reel="1"]')) continue;
                  var cur = el.parentElement;
                  var best = null;
                  var prevH = 0;
                  for(var step=0; step<14 && cur && cur !== document.body; step++){
                    var role = (cur.getAttribute && cur.getAttribute('role') || '').toLowerCase();
                    if(role === 'feed' || role === 'main' || cur.id === 'm_newsfeed_stream') break;
                    if(cur.querySelector && cur.querySelector('[role="feed"], #m_newsfeed_stream')) break;
                    var r = cur.getBoundingClientRect();
                    if(r.width >= 250 && r.height >= 160 && r.height <= 1050){
                      if(prevH > 0 && r.height > prevH * 1.5) break;
                      best = cur;
                      prevH = r.height;
                    } else if(prevH > 0 && r.height > prevH * 1.5){
                      break;
                    }
                    cur = cur.parentElement;
                  }
                  if(best && isSafeSinglePostCard(best)){
                    best.setAttribute('data-sb-fb-reel', '1');
                  }
                }
              }

              // Conservative header-scoped classifier: only checks Sponsored/Suggested badges in the top 180px of a single post card
              function classifyFbCard(card){
                if(card.querySelector && card.querySelector('a[href*="/ads/about"], a[href*="ad_id="]')){
                  return 'ad';
                }
                var cr = card.getBoundingClientRect();
                var els = card.querySelectorAll('span, a, div, h2, h3, h4');
                var limit = Math.min(els.length, 48);
                for(var i=0; i<limit; i++){
                  var el = els[i];
                  if(el.children && el.children.length > 2) continue;
                  var er = el.getBoundingClientRect();
                  if(er.height <= 0 || (er.top - cr.top) > 180) continue;
                  var t = (el.textContent || '').trim().toLowerCase();
                  if(!t || t.length > 44) continue;
                  for(var a=0; a<AD_WORDS.length; a++){
                    if(t === AD_WORDS[a] || t.indexOf(AD_WORDS[a] + ' ') === 0 || t.indexOf(AD_WORDS[a] + '·') === 0 || t.indexOf(AD_WORDS[a] + ' ·') === 0){
                      return 'ad';
                    }
                  }
                  for(var s=0; s<SUG_WORDS.length; s++){
                    if(t === SUG_WORDS[s] || t.indexOf(SUG_WORDS[s]) === 0){
                      return 'suggested';
                    }
                  }
                }
                return 'post';
              }

              function markStoriesTray(){
                if(!S.fbCfg.blockStories || !isHomePath(normPath())) return;
                var cands = document.querySelectorAll('a, button, div[role="button"], span');
                for(var i=0; i<cands.length && i<120; i++){
                  var t = (cands[i].textContent || '').trim().toLowerCase();
                  if(t === 'create story' || t === 'add to story'){
                    var cur = cands[i].parentElement;
                    var best = null;
                    for(var step=0; step<10 && cur && cur !== document.body; step++){
                      var r = cur.getBoundingClientRect();
                      if(r.width >= window.innerWidth * 0.8 && r.height >= 120 && r.height <= 360){
                        if(!cur.querySelector('[role="feed"], #m_newsfeed_stream')) best = cur;
                      } else if(r.height > 400){
                        break;
                      }
                      cur = cur.parentElement;
                    }
                    if(best) best.setAttribute('data-sb-fb-stories', '1');
                    break;
                  }
                }
              }

              // Strict, reversible "You're all caught up" anti-endless-scroll boundary on Home feed
              function enforceFbCaughtUpWall(cards){
                var p = normPath();
                if(!S.fbCfg.catchUpWall || !isHomePath(p)){
                  S.fbCaughtUpMaxY = null;
                  var oldCard = document.getElementById('sb-fb-caughtup-wall-card');
                  if(oldCard) oldCard.remove();
                  var oldBelow = document.querySelectorAll('[data-sb-fb-below-wall="1"]');
                  for(var x=0; x<oldBelow.length; x++) oldBelow[x].removeAttribute('data-sb-fb-below-wall');
                  return;
                }
                var divider = null;
                var cands = document.querySelectorAll('h2, h3, span, div');
                for(var i=0; i<cands.length && i<260; i++){
                  var el = cands[i];
                  if(el.id === 'sb-fb-caughtup-wall-card') continue;
                  if(el.children && el.children.length > 3) continue;
                  var txt = (el.textContent || '').trim().toLowerCase();
                  if(!txt || txt.length > 90) continue;
                  for(var w=0; w<CAUGHT_UP_WORDS.length; w++){
                    if(txt === CAUGHT_UP_WORDS[w] || txt.indexOf(CAUGHT_UP_WORDS[w]) !== -1){
                      var wrap = el.closest('article, [data-tracking-duration-id], section');
                      divider = (wrap && isSafeSinglePostCard(wrap)) ? wrap : el;
                      break;
                    }
                  }
                  if(divider) break;
                }
                if(!divider){
                  S.fbCaughtUpMaxY = null;
                  return;
                }
                var dRect = divider.getBoundingClientRect();
                if(dRect.height <= 0) return;
                var dividerDocBottom = dRect.bottom + window.scrollY;

                for(var a=0; a<cards.length; a++){
                  var art = cards[a];
                  if(art === divider || art.contains(divider)) continue;
                  var aTop = art.getBoundingClientRect().top + window.scrollY;
                  if(aTop >= dividerDocBottom - 16){
                    art.setAttribute('data-sb-fb-below-wall', '1');
                  }
                }
                if(!document.getElementById('sb-fb-caughtup-wall-card')){
                  var card = document.createElement('div');
                  card.id = 'sb-fb-caughtup-wall-card';
                  card.style.cssText = 'margin:16px 16px 32px;padding:18px 16px;border-radius:20px;background:rgba(136,57,239,0.14);border:1px solid rgba(136,57,239,0.45);text-align:center;color:#ffffff;font-family:-apple-system,system-ui,sans-serif;';
                  card.innerHTML = '<div style="font-size:13px;font-weight:700;color:#b983ff;margin-bottom:4px;">YOU\'RE ALL CAUGHT UP</div>'
                    + '<div style="font-size:13px;color:#d0d4dc;">Suggested Posts are blocked so you stay in control.</div>';
                  divider.insertAdjacentElement('afterend', card);
                }
                var cardEl = document.getElementById('sb-fb-caughtup-wall-card');
                var boundaryBottom = cardEl ? (cardEl.getBoundingClientRect().bottom + window.scrollY) : dividerDocBottom;
                S.fbCaughtUpMaxY = Math.max(0, Math.round(boundaryBottom - window.innerHeight + 36));
                if(window.scrollY > S.fbCaughtUpMaxY + 12){
                  window.scrollTo({ top: S.fbCaughtUpMaxY, behavior: 'smooth' });
                }
              }

              function cleanFb(){
                if(document.hidden) return;
                enforceFbRoute();
                stripFbChrome();
                markStoriesTray();

                var p = normPath();
                if(isDmPath(p) || isAuthPath(p)) return;
                if(!S.fbCounted) S.fbCounted = new WeakSet();
                if(!S.fbCountedIds) S.fbCountedIds = {};

                markInlineReelsCards();
                var cards = findSafeFeedCards();

                for(var i=0; i<cards.length; i++){
                  var card = cards[i];
                  if(card.getAttribute('data-sb-fb-reel') === '1') continue;

                  // Check for inline Reels shelf heading inside a single post card
                  if(S.fbCfg.blockReels){
                    var hasReelLink = !!card.querySelector('a[href*="/reel/"], a[href*="/reels/"]');
                    if(hasReelLink && card.getBoundingClientRect().height <= 1050){
                      card.setAttribute('data-sb-fb-reel', '1');
                      continue;
                    }
                  }

                  var kind = classifyFbCard(card);
                  if(kind === 'ad'){
                    card.setAttribute('data-sb-fb-ad', '1');
                    card.removeAttribute('data-sb-fb-suggested');
                  } else if(kind === 'suggested'){
                    card.setAttribute('data-sb-fb-suggested', '1');
                    card.removeAttribute('data-sb-fb-ad');
                  }

                  if(S.fbCfg.sessionBanner && isHomePath(p)){
                    var trackId = card.getAttribute('data-tracking-duration-id') || card.getAttribute('id') || '';
                    var already = S.fbCounted.has(card) || (trackId && S.fbCountedIds[trackId]);
                    if(!already){
                      var r = card.getBoundingClientRect();
                      var isShielded = (kind === 'ad' && S.fbCfg.blockAds) || (kind === 'suggested' && S.fbCfg.blockSuggested);
                      if(isShielded || (r.height >= 140 && r.bottom > 0 && r.top < window.innerHeight)){
                        S.fbCounted.add(card);
                        if(trackId) S.fbCountedIds[trackId] = true;
                        try{
                          window.zie1shuld && window.zie1shuld.bannerEvent(JSON.stringify({
                            type: 'count',
                            kind: isShielded ? kind : 'post',
                            previousKind: ''
                          }));
                        }catch(_){}
                      }
                    }
                  }
                }
                enforceFbCaughtUpWall(cards);
              }

              if(!S.fbInterceptorsInstalled){
                S.fbInterceptorsInstalled = true;
                var touchStartY = 0;

                // Capture-phase click handler: record DM shared clicks & block Reel/Watch taps before SPA starts transitioning
                document.addEventListener('click', function(ev){
                  var p = normPath();
                  if(isDmPath(p)){
                    var dmLink = ev.target && ev.target.closest ? ev.target.closest('a[href]') : null;
                    var dmHref = dmLink ? (dmLink.getAttribute('href') || '').toLowerCase() : '';
                    if(dmHref.indexOf('/reel') !== -1 || dmHref.indexOf('/watch') !== -1 || dmHref.indexOf('/share/') !== -1 || dmHref.indexOf('/posts/') !== -1 || dmHref.indexOf('/story.php') !== -1 || dmHref.indexOf('/permalink.php') !== -1 || dmHref.indexOf('/photo') !== -1){
                      S.fbLastDmChatUrl = location.href;
                      S.fbLastDmAt = Date.now();
                    }
                    return;
                  }
                  if(S.fbCfg && S.fbCfg.blockReels){
                    var node = ev.target;
                    for(var hop=0; hop<14 && node && node !== document.body; hop++){
                      if(node.getAttribute){
                        if(node.getAttribute('data-sb-fb-reel') === '1'){
                          ev.preventDefault(); ev.stopPropagation(); ev.stopImmediatePropagation();
                          try{ window.zie1shuld && window.zie1shuld.onReelBlocked('facebook'); }catch(_){}
                          return;
                        }
                        var aria = node.getAttribute('aria-label') || '';
                        if(/(?:view reel|reel video)/i.test(aria)){
                          ev.preventDefault(); ev.stopPropagation(); ev.stopImmediatePropagation();
                          try{ window.zie1shuld && window.zie1shuld.onReelBlocked('facebook'); }catch(_){}
                          return;
                        }
                        var href = (node.getAttribute('href') || '').toLowerCase();
                        if(href && (href.indexOf('/reel/') !== -1 || href.indexOf('/reels') !== -1 || href.indexOf('/watch') !== -1)){
                          ev.preventDefault(); ev.stopPropagation(); ev.stopImmediatePropagation();
                          try{ window.zie1shuld && window.zie1shuld.onReelBlocked('facebook'); }catch(_){}
                          return;
                        }
                      }
                      node = node.parentElement;
                    }
                  }
                }, true);

                document.addEventListener('touchstart', function(ev){
                  if(ev.touches && ev.touches.length) touchStartY = ev.touches[0].clientY;
                }, { passive: true });

                document.addEventListener('touchmove', function(ev){
                  if(!ev.touches || !ev.touches.length) return;
                  var dy = touchStartY - ev.touches[0].clientY;
                  // 1) DM Scroll-Lock: intercept swipe past a shared Reel / Watch video opened from Messages
                  if(S.fbCfg && S.fbCfg.dmScrollLock && S.fbDmShared && !S.fbDmShared.locked){
                    var p = normPath();
                    if((p.indexOf('/reel') === 0 || p.indexOf('/watch') === 0 || p.indexOf('/share/r') === 0 || p.indexOf('/share/v') === 0) && Math.abs(dy) > 65){
                      if(ev.cancelable) ev.preventDefault();
                      fireFbDmScrollLock();
                      return;
                    }
                  }
                  // 2) Home "You're all caught up" strict anti-endless-scroll snap-back
                  if(S.fbCfg && S.fbCfg.catchUpWall && S.fbCaughtUpMaxY !== null && S.fbCaughtUpMaxY !== undefined && dy > 8 && window.scrollY >= S.fbCaughtUpMaxY - 4){
                    if(ev.cancelable) ev.preventDefault();
                    window.scrollTo({ top: S.fbCaughtUpMaxY, behavior: 'smooth' });
                    try{ window.zie1shuld && window.zie1shuld.onCaughtUpBoundary(); }catch(_){}
                  }
                }, { passive: false });

                window.addEventListener('wheel', function(ev){
                  if(S.fbCfg && S.fbCfg.dmScrollLock && S.fbDmShared && !S.fbDmShared.locked){
                    var p = normPath();
                    if((p.indexOf('/reel') === 0 || p.indexOf('/watch') === 0) && Math.abs(ev.deltaY) > 85){
                      if(ev.cancelable) ev.preventDefault();
                      fireFbDmScrollLock();
                      return;
                    }
                  }
                  if(S.fbCfg && S.fbCfg.catchUpWall && S.fbCaughtUpMaxY !== null && S.fbCaughtUpMaxY !== undefined && ev.deltaY > 0 && window.scrollY >= S.fbCaughtUpMaxY - 4){
                    if(ev.cancelable) ev.preventDefault();
                    window.scrollTo({ top: S.fbCaughtUpMaxY, behavior: 'smooth' });
                  }
                }, { passive: false });

                window.addEventListener('scroll', function(){
                  if(S.fbCfg && S.fbCfg.catchUpWall && S.fbCaughtUpMaxY !== null && S.fbCaughtUpMaxY !== undefined && window.scrollY > S.fbCaughtUpMaxY + 6){
                    window.scrollTo({ top: S.fbCaughtUpMaxY, behavior: 'smooth' });
                  }
                  if(S.fbCfg && S.fbCfg.dmScrollLock && S.fbDmShared && !S.fbDmShared.locked && Date.now() - S.fbDmShared.openedAt > 500){
                    var p = normPath();
                    if((p.indexOf('/reel') === 0 || p.indexOf('/watch') === 0) && window.scrollY > 90){
                      fireFbDmScrollLock();
                    } else if(p === '/story.php' || p === '/permalink.php' || p.indexOf('/posts/') !== -1){
                      var firstArt = document.querySelector('article');
                      if(firstArt){
                        var limitY = (firstArt.getBoundingClientRect().bottom + window.scrollY) - window.innerHeight + 90;
                        if(limitY > 0 && window.scrollY > limitY){
                          fireFbDmScrollLock();
                        }
                      }
                    }
                  }
                }, { passive: true });

                // Swallow auto-fired Facebook SPA replaceState/pushState calls to /reel (native_in_feed_unit)
                // BEFORE they mutate location.href — eliminates the infinite reload / white Meta splash loop!
                function shouldSwallowHistoryUrl(url){
                  if(!url) return false;
                  var raw = String(url);
                  if(S.fbCfg && S.fbCfg.blockReels){
                    if(isAutoInjectedFeedReelNav(raw)) return true;
                    if(isReelOrWatchUrl(raw)){
                      var fromDm = isDmPath(normPath()) || (S.fbCfg.dmScrollLock && S.fbLastDmChatUrl && (Date.now() - (S.fbLastDmAt || 0) < 60000));
                      if(!fromDm) return true;
                    }
                  }
                  if(S.fbCfg && S.fbCfg.dmsOnly){
                    var targetP = normPath(raw);
                    if(!isDmPath(targetP) && !isAuthPath(targetP)) return true;
                  }
                  if(S.fbCfg && S.fbCfg.marketplaceMode){
                    var mp = normPath(raw);
                    if(mp.indexOf('/marketplace') !== 0 && !isDmPath(mp) && !isAuthPath(mp) && mp.indexOf('/item/') !== 0 && mp.indexOf('/commerce/') !== 0 && mp.indexOf('/menu') !== 0 && mp.indexOf('/bookmarks') !== 0 && mp.indexOf('/settings') !== 0 && mp.indexOf('/search') !== 0 && mp.indexOf('/profile.php') !== 0){
                      return true;
                    }
                  }
                  return false;
                }

                var _ps = history.pushState;
                var _rs = history.replaceState;
                history.pushState = function(){
                  if(shouldSwallowHistoryUrl(arguments[2])) return;
                  var r = _ps.apply(this, arguments);
                  setTimeout(enforceFbRoute, 50);
                  return r;
                };
                history.replaceState = function(){
                  if(shouldSwallowHistoryUrl(arguments[2])) return;
                  var r = _rs.apply(this, arguments);
                  setTimeout(enforceFbRoute, 50);
                  return r;
                };
                window.addEventListener('popstate', function(){ setTimeout(enforceFbRoute, 50); });

                // Debounced MutationObserver keeps Reels/Ads hidden smoothly without DOM thrashing
                try{
                  if('MutationObserver' in window){
                    var pending = false;
                    var mo = new MutationObserver(function(){
                      if(document.hidden || pending) return;
                      pending = true;
                      setTimeout(function(){
                        pending = false;
                        try{ cleanFb(); }catch(_){}
                      }, 280);
                    });
                    var attach = function(){
                      if(document.body) mo.observe(document.body, { childList: true, subtree: true });
                    };
                    if(document.body) attach();
                    else document.addEventListener('DOMContentLoaded', attach, { once: true });
                  }
                }catch(_){}
              }

              cleanFb();
              if(!S.fbCleanLoop){ S.fbCleanLoop = setInterval(cleanFb, 1000); }
            })();
        """.trimIndent() + "\n"
    }

    private fun buildTikTokRulesJs(r: PlatformWebRules, isKid: Boolean): String {
        return """
            (function(){
              var css=[];
              if(${r.ttBlockExplore || isKid}){css.push('a[href*="/explore"], [data-e2e="nav-explore"]{display:none!important;}');}
              if(${r.ttBlockLive || isKid}){css.push('a[href*="/live"], [data-e2e="nav-live"]{display:none!important;}');}
              if(${r.ttBlockShop || isKid}){css.push('a[href*="/shop"], [data-e2e="nav-shop"]{display:none!important;}');}
              if(${r.ttBlockSearch}){css.push('[data-e2e="search-box"], a[href*="/search"]{display:none!important;}');}
              if(${r.ttBlockUpload || isKid}){css.push('a[href*="/upload"], [data-e2e="upload-icon"]{display:none!important;}');}
              var old=document.getElementById('zie1shuld-tt-css');
              if(old) old.remove();
              var st=document.createElement('style');
              st.id='zie1shuld-tt-css';
              st.textContent=css.join(' ');
              (document.head||document.documentElement).appendChild(st);
              if(${r.ttDmsOnly} && location.pathname.indexOf('/messages')===-1 && location.pathname.indexOf('/login')===-1){
                location.replace('https://www.tiktok.com/messages');
              }
            })();
        """.trimIndent() + "\n"
    }

    private fun buildTwitterRulesJs(r: PlatformWebRules, isKid: Boolean): String {
        return """
            (function(){
              var css=[];
              if(${r.twBlockTrending || isKid}){css.push('[aria-label*="Timeline: Trending" i], a[href="/explore"]{display:none!important;}');}
              if(${r.twGrayscale}){css.push('html{filter:grayscale(100%)!important;}');}
              var old=document.getElementById('zie1shuld-tw-css');
              if(old) old.remove();
              var st=document.createElement('style');
              st.id='zie1shuld-tw-css';
              st.textContent=css.join(' ');
              (document.head||document.documentElement).appendChild(st);
              if(${r.twBlockForYou || isKid}){
                setInterval(function(){
                  var tabs=document.querySelectorAll('[role="tab"]');
                  if(tabs.length>=2){
                    var t0=(tabs[0].textContent||'').toLowerCase();
                    if(t0.indexOf('for you')!==-1){
                      tabs[0].style.setProperty('display','none','important');
                      if(tabs[0].getAttribute('aria-selected')==='true'){ tabs[1].click(); }
                    }
                  }
                  if(${r.twBlockPromoted}){
                    var tweets=document.querySelectorAll('article[data-testid="tweet"]');
                    for(var i=0;i<tweets.length;i++){
                      if((tweets[i].textContent||'').indexOf('Ad')!==-1 && tweets[i].querySelector('[data-testid="placementTracking"]')){
                        tweets[i].style.setProperty('display','none','important');
                      }
                    }
                  }
                }, 800);
              }
            })();
        """.trimIndent() + "\n"
    }

    private fun buildLinkedInRulesJs(r: PlatformWebRules, isKid: Boolean): String {
        return """
            (function(){
              var css=[];
              if(${r.liBlockNews || isKid}){css.push('[data-view-name*="news"], .news-module, aside[aria-label*="News" i]{display:none!important;}');}
              if(${r.liBlockGames || isKid}){css.push('a[href*="/games"], [data-view-name*="game"]{display:none!important;}');}
              if(${r.liGrayscale}){css.push('html{filter:grayscale(100%)!important;}');}
              var old=document.getElementById('zie1shuld-li-css');
              if(old) old.remove();
              var st=document.createElement('style');
              st.id='zie1shuld-li-css';
              st.textContent=css.join(' ');
              (document.head||document.documentElement).appendChild(st);
              if(${r.liBlockPromoted}){
                setInterval(function(){
                  var posts=document.querySelectorAll('.feed-shared-update-v2, article');
                  for(var i=0;i<posts.length;i++){
                    var txt=(posts[i].textContent||'').toLowerCase();
                    if(txt.indexOf('promoted')!==-1){
                      posts[i].style.setProperty('display','none','important');
                    }
                  }
                }, 900);
              }
            })();
        """.trimIndent() + "\n"
    }

    private fun buildSnapchatRulesJs(r: PlatformWebRules, isKid: Boolean): String {
        val blockSpot = r.snapBlockSpotlight || isKid
        val blockDisc = r.snapBlockDiscover || isKid
        val blockDl = r.snapBlockDownloadPrompts
        return """
            (function(){
              var css=[];
              css.push('[class*="app-banner"], [class*="AppBanner"], a[href*="app.link"], [class*="OpenInApp" i]{display:none!important;}');
              if($blockDl){css.push('[class*="download" i]:not(video):not(audio){display:none!important;}');}
              if($blockSpot){css.push('a[href*="/spotlight"], [data-testid*="spotlight" i]{display:none!important;}');}
              if($blockDisc){css.push('a[href*="/discover"], [data-testid*="discover" i]{display:none!important;}');}
              var old=document.getElementById('zie1shuld-11');
              if(old) old.remove();
              var st=document.createElement('style');
              st.id='zie1shuld-11';
              st.textContent=css.join(' ');
              (document.head||document.documentElement).appendChild(st);
              if($blockSpot && location.pathname.toLowerCase().indexOf('/spotlight')===0){
                try{window.zie1shuld && window.zie1shuld.onReelBlocked('snapchat');}catch(_){}
                location.replace('https://web.snapchat.com/');
              }
              if($blockDisc && location.pathname.toLowerCase().indexOf('/discover')===0){
                location.replace('https://web.snapchat.com/');
              }
            })();
        """.trimIndent() + "\n"
    }

    private fun buildRedditRulesJs(r: PlatformWebRules, isKid: Boolean): String {
        return """
            (function(){
              var css=[];
              if(${r.redditBlockPopular || isKid}){css.push('a[href="/r/popular/"], a[href*="/r/popular"]{display:none!important;}');}
              if(${r.redditBlockNews || isKid}){css.push('a[href="/r/news/"], a[href*="/t/news"]{display:none!important;}');}
              if(${r.redditBlockLatest}){css.push('a[href*="/latest"]{display:none!important;}');}
              var old=document.getElementById('zie1shuld-rd-css');
              if(old) old.remove();
              var st=document.createElement('style');
              st.id='zie1shuld-rd-css';
              st.textContent=css.join(' ');
              (document.head||document.documentElement).appendChild(st);
              if(${r.redditBlockPopular || isKid} && location.pathname.toLowerCase().indexOf('/r/popular')===0){
                location.replace('https://www.reddit.com/');
              }
            })();
        """.trimIndent() + "\n"
    }

    private const val SCROLL_RESTORE_JS = """
        (function(){
          var S=(function(){var K=Symbol.for('zie1shuld');var c=window[K];if(!c){c=window[K]={};}return c;})();
          if(S.scroll) return;
          S.scroll = true;
          var scrollMap = {};
          var origPush = history.pushState;
          var origReplace = history.replaceState;
          history.pushState = function(){ scrollMap[location.pathname] = window.scrollY; return origPush.apply(this, arguments); };
          history.replaceState = function(){ scrollMap[location.pathname] = window.scrollY; return origReplace.apply(this, arguments); };
          window.addEventListener('popstate', function(){
            var saved = scrollMap[location.pathname];
            if(saved > 0){ setTimeout(function(){ window.scrollTo(0, saved); }, 300); }
          });
        })();
    """

    private const val VIDEO_WAKE_LOCK_JS = """
        (function(){
          var S=(function(){var K=Symbol.for('zie1shuld');var c=window[K];if(!c){c=window[K]={};}return c;})();
          if(S.videoWakeInstalled) return;
          S.videoWakeInstalled = true;
          var playing = 0;
          function callBridge(on){ try{ window.zie1shuld && window.zie1shuld.setKeepScreenOn(on?1:0); }catch(_){} }
          function bump(d){ var b=playing; playing=Math.max(0,playing+d); if(b===0&&playing>0)callBridge(true); else if(b>0&&playing===0)callBridge(false); }
          function attach(v){
            if(!v || v._sbWake) return;
            v._sbWake = true;
            if(!v.paused && !v.ended && v.readyState>2) bump(1);
            v.addEventListener('play', function(){ v._sbCnt=true; bump(1); });
            v.addEventListener('pause', function(){ if(v._sbCnt){v._sbCnt=false; bump(-1);} });
            v.addEventListener('ended', function(){ if(v._sbCnt){v._sbCnt=false; bump(-1);} });
          }
          function scan(r){ try{ var vs=(r||document).getElementsByTagName('video'); for(var i=0;i<vs.length;i++)attach(vs[i]); }catch(_){} }
          scan(document);
          try{
            new MutationObserver(function(ms){ ms.forEach(function(m){ for(var i=0;i<m.addedNodes.length;i++){ var n=m.addedNodes[i]; if(n&&n.nodeType===1){ if(n.tagName==='VIDEO')attach(n); else if(n.getElementsByTagName)scan(n); } } }); })
              .observe(document.documentElement||document.body||document,{childList:true,subtree:true});
          }catch(_){}
        })();
    """

    private const val YT_SHORTS_EARLY_CSS_JS = """
        (function(){
          if(document.getElementById('zie1shuld-15')) return;
          var s=document.createElement('style');
          s.id='zie1shuld-15';
          s.textContent='ytm-reel-shelf-renderer,ytm-shorts-lockup-view-model,ytm-pivot-bar-item-renderer[tab-identifier="FEshorts"],ytm-pivot-bar-item-renderer[tab-identifier="shorts"],ytm-pivot-bar-renderer a[href*="/shorts"],ytm-bottom-navigation-item-renderer[data-tab-identifier="shorts"],ytm-bottom-navigation-item-renderer[data-tab-identifier="FEshorts"]{display:none!important}';
          (document.head||document.documentElement||document).appendChild(s);
        })();
    """

    private const val YT_BACKGROUND_VISIBILITY_JS = """
        (function(){
          try{
            Object.defineProperty(document,'hidden',{get:function(){return false;},configurable:true});
            Object.defineProperty(document,'visibilityState',{get:function(){return 'visible';},configurable:true});
            window.addEventListener('visibilitychange',function(e){e.stopImmediatePropagation();},true);
          }catch(_){}
        })();
    """

    private const val SNAPCHAT_EARLY_MOCK_JS = """
        (function(){
          var S=(function(){var K=Symbol.for('zie1shuld');var c=window[K];if(!c){c=window[K]={};}return c;})();
          if(S.snEarly) return;
          S.snEarly = true;
          try{
            var mockReg={active:null,installing:null,waiting:null,scope:'/',updateViaCache:'imports',
              navigationPreload:{enable:function(){return Promise.resolve();},disable:function(){return Promise.resolve();},setHeaderValue:function(){return Promise.resolve();},getState:function(){return Promise.resolve({enabled:false,headerValue:'true'});}},
              update:function(){return Promise.resolve(this);},unregister:function(){return Promise.resolve(true);},showNotification:function(){return Promise.resolve();},getNotifications:function(){return Promise.resolve([]);},addEventListener:function(){},removeEventListener:function(){},dispatchEvent:function(){return true;}};
            var mockSW={controller:null,ready:Promise.resolve(mockReg),oncontrollerchange:null,onmessage:null,onmessageerror:null,register:function(){return Promise.resolve(mockReg);},getRegistration:function(){return Promise.resolve(mockReg);},getRegistrations:function(){return Promise.resolve([mockReg]);},startMessages:function(){},addEventListener:function(){},removeEventListener:function(){},dispatchEvent:function(){return true;}};
            Object.defineProperty(navigator,'serviceWorker',{get:function(){return mockSW;},configurable:true,enumerable:true});
          }catch(_){}
          try{
            window.Notification=function(t,o){this.title=t;this.body=(o&&o.body)||'';this.close=function(){};this.addEventListener=function(){};this.removeEventListener=function(){};};
            window.Notification.permission='default';
            window.Notification.requestPermission=function(cb){if(cb)cb('denied');return Promise.resolve('denied');};
          }catch(_){}
          try{ Object.defineProperty(navigator,'maxTouchPoints',{get:function(){return S.snCall?5:0;},configurable:true}); }catch(_){}
          ['ontouchstart','ontouchmove','ontouchend','ontouchcancel'].forEach(function(p){
            try{ Object.defineProperty(window,p,{get:function(){return S.snCall?null:undefined;},set:function(){},configurable:true}); }catch(_){}
          });
          try{ Object.defineProperty(navigator,'standalone',{get:function(){return false;},configurable:true}); }catch(_){}
          try{ Object.defineProperty(navigator,'userAgentData',{get:function(){return undefined;},configurable:true}); }catch(_){}
        })();
    """

    private const val IG_USE_APP_DISMISSER_V5_JS = """
        (function(){
          if(!window.location.hostname.includes('instagram.com')) return;
          if(!document.getElementById('zie1shuld-07')){
            var style=document.createElement('style');
            style.id='zie1shuld-07';
            style.textContent='[aria-label="Open app" i],[aria-label="Use app" i],[aria-label="Open in app" i],[aria-label="Usar app" i],[aria-label="Usar la app" i],[aria-label="استخدام التطبيق" i],[aria-label="افتح في التطبيق" i],[aria-label*="open instagram app" i],[data-testid*="open-app-cta" i],[data-testid*="use_app" i],[data-testid*="install_app" i]{display:none!important;visibility:hidden!important;pointer-events:none!important;}';
            (document.head||document.documentElement||document).appendChild(style);
          }
          var SEARCH=['use the app','open in app','switch to app','get the app','usar app','usar la app',"utiliser l'app",'app verwenden',"usa l'app",'usar o app','utilizar a app','アプリを使う','استخدام التطبيق'];
          function hidePrompts(){
            var els=document.querySelectorAll('a,button,div[role="button"]');
            for(var i=0;i<els.length;i++){
              var el=els[i];
              var txt=(el.textContent||'').toLowerCase().trim();
              if(!txt || txt.length>50) continue;
              for(var j=0;j<SEARCH.length;j++){
                if(txt.indexOf(SEARCH[j])!==-1){
                  var p=el.parentElement;
                  if(p && p.getBoundingClientRect().height<120 && !p.querySelector('article,main,nav')){
                    p.style.setProperty('display','none','important');
                  } else {
                    el.style.setProperty('display','none','important');
                  }
                  break;
                }
              }
            }
          }
          hidePrompts();
          var c=0, iv=setInterval(function(){hidePrompts(); if(++c>=25) clearInterval(iv);}, 600);
        })();
    """
}
