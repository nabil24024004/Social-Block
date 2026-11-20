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
                sb.append(buildInstagramRulesJs(rules, isKid))
                if (rules.igSessionBannerEnabled) {
                    sb.append(buildInstagramSessionBannerJs(labelsJson))
                }
                sb.append(readAsset(context, "instagram_feed_play_icon.js")).append('\n')
                sb.append(readAsset(context, "instagram_post_zoom.js")).append('\n')
                sb.append(readAsset(context, "instagram_comments_open.js")).append('\n')
                sb.append(readAsset(context, "instagram_comments_panel.js")).append('\n')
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
                sb.append(buildFacebookRulesJs(rules, isKid))
                val fbCfg = """{"hosts":["m.facebook.com","www.facebook.com","facebook.com"],"bridge":"zie1shuld","effective":{"fb_hideHome":${rules.fbHideHome},"fb_hidePeople":${rules.fbHidePeople},"fb_hideMessenger":${rules.fbHideMessenger},"fb_hideNotifications":${rules.fbHideNotifications},"fb_hideMarketplace":${rules.fbHideMarketplace},"fb_marketplaceMode":${rules.fbMarketplaceMode},"fb_blockAds":${rules.fbBlockAds},"fb_onlyMyNetwork":${rules.fbOnlyMyNetwork}}}"""
                val fbAsset = readAsset(context, "kid_facebook_controls.js")
                    .replace("__NAMESPACE__", "zie1shuld")
                    .replace("(/*CONFIG*/null)", "($fbCfg)")
                sb.append(fbAsset).append('\n')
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

    private fun buildInstagramEarlyCss(r: PlatformWebRules, isKid: Boolean): String {
        val css = mutableListOf<String>()
        if (r.igBlockReels || isKid) {
            css += "a[href*=\"/reels\"], a[href*=\"/reel/\"] { display: none !important; }"
        }
        if (r.igBlockExplore || isKid) {
            css += "a[href*=\"/explore\"] { display: none !important; }"
        }
        if (r.igBlockStories) {
            css += "div[role=\"menu\"] canvas, section ul[class] > li div[role=\"button\"] canvas { display: none !important; }"
        }
        if (r.igBlockSaved) {
            css += "a[href*=\"/saved\"] { display: none !important; }"
        }
        if (css.isEmpty()) return ""
        val joined = css.joinToString(" ").replace("'", "\\'")
        return """
            (function(){
              if(document.getElementById('zie1shuld-ig-early')) return;
              var st=document.createElement('style');
              st.id='zie1shuld-ig-early';
              st.textContent='$joined';
              (document.head||document.documentElement||document).appendChild(st);
            })();
        """.trimIndent() + "\n"
    }

    private fun buildInstagramRulesJs(r: PlatformWebRules, isKid: Boolean): String {
        val blockReels = r.igBlockReels || isKid
        val blockExplore = r.igBlockExplore || isKid
        return """
            (function(){
              var S=(function(){var K=Symbol.for('zie1shuld');var c=window[K];if(!c){c=window[K]={};}return c;})();
              S.igCfg = {
                blockReels: $blockReels,
                blockExplore: $blockExplore,
                blockStories: ${r.igBlockStories},
                blockFeed: ${r.igBlockFeed},
                blockSuggested: ${r.igBlockSuggested || isKid},
                blockAds: ${r.igBlockAds},
                dmsOnly: ${r.igDmsOnly}
              };
              function enforceRoute(){
                var p=(location.pathname||'').toLowerCase();
                if(S.igCfg.dmsOnly && !p.startsWith('/direct') && !p.startsWith('/accounts')){
                  location.replace('https://www.instagram.com/direct/inbox/');
                  return;
                }
                if(S.igCfg.blockReels && (p.startsWith('/reels') || p.startsWith('/reel/'))){
                  try{window.zie1shuld && window.zie1shuld.onReelBlocked('instagram');}catch(_){}
                  location.replace('https://www.instagram.com/');
                  return;
                }
                if(S.igCfg.blockExplore && p.startsWith('/explore')){
                  try{window.zie1shuld && window.zie1shuld.onBlockingEvent('instagram','reel_blocked');}catch(_){}
                  location.replace('https://www.instagram.com/');
                  return;
                }
              }
              function cleanFeed(){
                enforceRoute();
                if(S.igCfg.blockFeed && (location.pathname==='/' || location.pathname==='')){
                  var main=document.querySelector('main');
                  if(main) main.style.setProperty('opacity','0.02','important');
                }
                var articles=document.querySelectorAll('article');
                var L=(S.pickLabels && S.pickLabels()) || {};
                var adL=L.adLabels || ['sponsored'];
                var sugL=L.suggestedLabels || ['suggested for you','suggested posts'];
                for(var i=0;i<articles.length;i++){
                  var a=articles[i];
                  if(a.getAttribute('data-sb-clean')) continue;
                  var txt=(a.textContent||'').toLowerCase();
                  var hide=false;
                  if(S.igCfg.blockAds){
                    for(var j=0;j<adL.length;j++){if(txt.indexOf(adL[j])!==-1){hide=true;break;}}
                  }
                  if(!hide && S.igCfg.blockSuggested){
                    for(var k=0;k<sugL.length;k++){if(txt.indexOf(sugL[k])!==-1){hide=true;break;}}
                  }
                  if(hide){
                    a.style.setProperty('display','none','important');
                    a.setAttribute('data-sb-clean','1');
                  }
                }
              }
              cleanFeed();
              if(!S.igLoop){ S.igLoop=setInterval(cleanFeed, 750); }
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

    private fun buildFacebookRulesJs(r: PlatformWebRules, isKid: Boolean): String {
        val blockReels = r.fbBlockReels || isKid
        return """
            (function(){
              var S=(function(){var K=Symbol.for('zie1shuld');var c=window[K];if(!c){c=window[K]={};}return c;})();
              var css=[];
              if(${r.fbHideHome}){css.push('[aria-label*="Home" i], a[href="/home.php"]{display:none!important;}');}
              if(${r.fbHidePeople}){css.push('[aria-label*="Friends" i], a[href*="/friends"]{display:none!important;}');}
              if(${r.fbHideMessenger}){css.push('[aria-label*="Messenger" i], a[href*="/messages"]{display:none!important;}');}
              if(${r.fbHideNotifications}){css.push('[aria-label*="Notifications" i], a[href*="/notifications"]{display:none!important;}');}
              if(${r.fbHideMarketplace}){css.push('[aria-label*="Marketplace" i], a[href*="/marketplace"]{display:none!important;}');}
              if($blockReels){
                css.push('a[href*="/reel"], a[href*="/reels"], a[href*="/watch"], [aria-label="Reels" i], [aria-label*="Reels" i], [aria-label="Video" i], [aria-label*="Reels and short videos" i], [data-sigil*="reel" i]{display:none!important;visibility:hidden!important;}');
              }
              var old=document.getElementById('zie1shuld-fb-css');
              if(old) old.remove();
              var st=document.createElement('style');
              st.id='zie1shuld-fb-css';
              st.textContent=css.join(' ');
              (document.head||document.documentElement).appendChild(st);
              if(${r.fbMarketplaceMode} && location.pathname.indexOf('/marketplace')===-1 && location.pathname.indexOf('/login')===-1){
                location.replace('https://m.facebook.com/marketplace/');
              }
              function cleanFb(){
                if($blockReels){
                  var u=(location.href||'').toLowerCase();
                  if(u.indexOf('/reel/')!==-1 || u.indexOf('/reels')!==-1 || u.indexOf('/watch')!==-1 || u.indexOf('fb_shorts_tab')!==-1){
                    try{window.zie1shuld && window.zie1shuld.onReelBlocked('facebook');}catch(_){}
                    location.replace('https://m.facebook.com/');
                    return;
                  }
                  // Hide bottom/top nav Reels or Video tabs
                  var navs=document.querySelectorAll('[role="tab"], [role="tablist"] a, nav a, [role="navigation"] a, [role="button"]');
                  for(var n=0;n<navs.length;n++){
                    var ne=navs[n];
                    var aria=(ne.getAttribute('aria-label')||'').toLowerCase();
                    var href=(ne.getAttribute('href')||'').toLowerCase();
                    if(aria==='reels' || aria==='video' || aria==='watch' || aria.indexOf('reels,')===0 || aria.indexOf('video,')===0 || href.indexOf('/reel')!==-1 || href.indexOf('/watch')!==-1){
                      ne.style.setProperty('display','none','important');
                    }
                  }
                  // Hide inline Home feed "Reels" carousel units
                  var units=document.querySelectorAll('article, [data-mcomponent="MContainer"], [data-tracking-duration-id], section');
                  for(var uIdx=0;uIdx<units.length;uIdx++){
                    var unit=units[uIdx];
                    if(unit.getAttribute('data-sb-fb-reel')) continue;
                    var hasReelLink=!!unit.querySelector('a[href*="/reel/"], a[href*="/reels/"]');
                    if(!hasReelLink){
                      var headers=unit.querySelectorAll('span, h2, h3, div');
                      for(var h=0;h<headers.length && h<16;h++){
                        var ht=(headers[h].textContent||'').trim().toLowerCase();
                        if(ht==='reels' || ht==='reels and short videos'){
                          var rect=unit.getBoundingClientRect();
                          if(rect.height>180 && rect.height<innerHeight*1.2){ hasReelLink=true; break; }
                        }
                      }
                    }
                    if(hasReelLink){
                      unit.style.setProperty('display','none','important');
                      unit.setAttribute('data-sb-fb-reel','1');
                    }
                  }
                }
                if(${r.fbBlockAds}){
                  var arts=document.querySelectorAll('article, [data-tracking-duration-id], [data-mcomponent="MContainer"]');
                  for(var i=0;i<arts.length;i++){
                    var t=(arts[i].textContent||'').toLowerCase();
                    if(t.indexOf('sponsored')!==-1 || t.indexOf('ad ·')!==-1 || t.indexOf('ad \u00b7')!==-1 || (${r.fbOnlyMyNetwork} && t.indexOf('suggested for you')!==-1)){
                      arts[i].style.setProperty('display','none','important');
                    }
                  }
                }
              }
              cleanFb();
              if(!S.fbCleanLoop){ S.fbCleanLoop=setInterval(cleanFb, 650); }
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
