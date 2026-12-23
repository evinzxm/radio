package com.evin.radio

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout

/**
 * RADIO — Neon Noir Android / Google TV host.
 * The complete interface is packaged locally in app/src/main/assets/index.html.
 */
class MainActivity : Activity() {
    private lateinit var webView: WebView
    private var fileChooserCallback: android.webkit.ValueCallback<Array<Uri>>? = null
    private val fileChooserRequest = 4102

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.rgb(11, 8, 18)
        window.navigationBarColor = Color.rgb(11, 8, 18)

        val isTv = packageManager.hasSystemFeature("android.software.leanback") ||
            resources.configuration.smallestScreenWidthDp >= 900
        if (isTv) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }

        webView = WebView(this).apply {
            setBackgroundColor(Color.rgb(11, 8, 18))
            isFocusable = true
            isFocusableInTouchMode = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    view: WebView?,
                    callback: android.webkit.ValueCallback<Array<Uri>>?,
                    params: FileChooserParams?
                ): Boolean {
                    fileChooserCallback?.onReceiveValue(null)
                    fileChooserCallback = callback
                    return try {
                        val intent = params?.createIntent() ?: Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                        }
                        startActivityForResult(intent, fileChooserRequest)
                        true
                    } catch (_: Exception) {
                        fileChooserCallback?.onReceiveValue(null)
                        fileChooserCallback = null
                        false
                    }
                }

                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                    android.util.Log.d("RADIO-WebView", "${message.message()}:${message.lineNumber()}")
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    // Keep local app navigation inside the packaged WebView.
                    return uri.scheme !in listOf("file", "https", "http", "blob", "data")
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    // Apply lightweight rendering and visualizer safeguards to the packaged UI.
                    view?.evaluateJavascript("""
                        (function () {
                          if (window.__radioPerformancePatchApplied) return;
                          window.__radioPerformancePatchApplied = true;

                          // The original visualizer schedules its next frame before checking
                          // whether playback is paused. Stop that loop while audio is paused
                          // and cap active visual updates to approximately 30 FPS.
                          var nativeRAF = window.requestAnimationFrame.bind(window);
                          var lastVisualFrame = 0;
                          window.requestAnimationFrame = function (callback) {
                            var audio = document.getElementById('audio');
                            if (audio && audio.paused) return 0;
                            return nativeRAF(function (timestamp) {
                              if (timestamp - lastVisualFrame >= 33) {
                                lastVisualFrame = timestamp;
                                callback(timestamp);
                              } else {
                                window.requestAnimationFrame(callback);
                              }
                            });
                          };

                          // Use a smaller FFT window for lower-cost audio analysis.
                          try {
                            var fftDescriptor = Object.getOwnPropertyDescriptor(
                              AnalyserNode.prototype, 'fftSize'
                            );
                            if (fftDescriptor && fftDescriptor.get && fftDescriptor.set) {
                              Object.defineProperty(AnalyserNode.prototype, 'fftSize', {
                                configurable: true,
                                get: function () { return fftDescriptor.get.call(this); },
                                set: function (value) {
                                  fftDescriptor.set.call(this, Math.min(value, 1024));
                                }
                              });
                            }
                          } catch (e) {}

                          // Reduce the visualizer workload from 40 bars to 24.
                          try {
                            if (Array.isArray(bars) && bars.length > 24) bars.length = 24;
                            if (Array.isArray(barLevels) && barLevels.length > 24) barLevels.length = 24;
                          } catch (e) {}

                          // Defer artwork loading and reduce expensive always-on visual effects.
                          var style = document.createElement('style');
                          style.textContent = [
                            '.disc{animation:none!important}',\n                            '.visual i:nth-child(n+25){display:none!important}',
                            '.player:before{display:none!important;filter:none!important}',
                            '.player,.collection,.dialog{box-shadow:0 8px 28px #0008!important}',
                            '.logo,.station-art{box-shadow:none!important}',
                            '.visual i,.visual.beat i{box-shadow:none!important;transition:opacity .12s linear}',
                            '.bottom,.modal{backdrop-filter:none!important;-webkit-backdrop-filter:none!important}',
                            '.station{transition:border-color .12s,background .12s!important}',
                            '.station:hover,.station.active{transform:none!important;box-shadow:none!important}',
                            '.btn{transition:background-color .12s,border-color .12s!important}',
                            '.btn:hover,.btn:focus-visible{transform:none!important;filter:none!important}'
                          ].join('');
                          (document.head || document.documentElement).appendChild(style);

                          function optimizeImages(root) {
                            if (!root || !root.querySelectorAll) return;
                            root.querySelectorAll('img').forEach(function (img) {
                              img.loading = 'lazy';
                              img.decoding = 'async';
                            });
                          }
                          optimizeImages(document);
                          new MutationObserver(function (records) {
                            records.forEach(function (record) {
                              record.addedNodes.forEach(function (node) {
                                if (node.nodeType === 1) {
                                  if (node.tagName === 'IMG') {
                                    node.loading = 'lazy';
                                    node.decoding = 'async';
                                  }
                                  optimizeImages(node);
                                }
                              });
                            });

                          }).observe(document.documentElement, {childList:true,subtree:true});

                          // Categorize the bundled station catalogue after the saved library loads.
                          // Only bundled stations still marked Other are changed; stream URLs,
                          // artwork, favourites and user-added stations are left intact.
                          var categoryNames = [
                            'Bollywood / Hindi','Malayalam','Tamil','Telugu','Kannada','Punjabi',
                            'English / Pop','Rock / Metal','Electronic / Dance','Jazz / Blues',
                            'Classical / Instrumental','Country','News / Talk','Sports',
                            'Religious / Devotional','Podcasts','Other'
                          ];
                          function classifyStation(station) {
                            var value = ((station.name || '') + ' ' + (station.url || '')).toLowerCase();
                            var has = function (words) { return words.some(function (w) { return value.indexOf(w) !== -1; }); };
                            if (has(['malayalam','malayali','kerala','keralam','മലയാളം'])) return 'Malayalam';
                            if (has(['tamil','தமிழ்'])) return 'Tamil';
                            if (has(['telugu','తెలుగు'])) return 'Telugu';
                            if (has(['kannada','ಕನ್ನಡ'])) return 'Kannada';
                            if (has(['punjabi','panjabi','ਪੰਜਾਬੀ'])) return 'Punjabi';
                            if (has(['bollywood','hindi','हिन्दी','हिंदी','desi'])) return 'Bollywood / Hindi';
                            if (has(['podcast','podcasts'])) return 'Podcasts';
                            if (has(['sports','sport','football','soccer','cricket','basketball','espn','fifa'])) return 'Sports';
                            if (has(['news','headline','current affairs','breaking news','talk radio','talkradio'])) return 'News / Talk';
                            if (has(['christian','gospel','worship','church','quran','islam','muslim','bible','devotional','bhajan','mantra'])) return 'Religious / Devotional';
                            if (has(['classical','symphony','orchestra','instrumental','piano','baroque','opera'])) return 'Classical / Instrumental';
                            if (has(['jazz','blues','smooth jazz','bebop'])) return 'Jazz / Blues';
                            if (has(['country music','country radio','bluegrass','nashville'])) return 'Country';
                            if (has(['rock','metal','punk','hardcore','grunge','alternative rock'])) return 'Rock / Metal';
                            if (has(['edm','electronic','dance','house','techno','trance','disco','rave'])) return 'Electronic / Dance';
                            if (has(['pop','top 40','hits','chart'])) return 'English / Pop';
                            return 'Other';
                          }
                          var categoryPasses = 0;
                          var categoryTimer = window.setInterval(function () {
                            categoryPasses++;
                            try {
                              if (!Array.isArray(stations) || !Array.isArray(builtInStations) ||
                                  typeof render !== 'function') {
                                if (categoryPasses > 40) window.clearInterval(categoryTimer);
                                return;
                              }
                              var count = document.getElementById('stationCount');
                              if (!count || count.textContent.trim() !== stations.length + ' stations') {
                                if (categoryPasses > 40) window.clearInterval(categoryTimer);
                                return;
                              }
                              var byUrl = new Map(builtInStations.map(function (s) { return [s.url, s]; }));
                              var changed = 0;
                              stations.forEach(function (station) {
                                if (!station || !byUrl.has(station.url) || (station.category && station.category !== 'Other')) return;
                                var category = classifyStation(station);
                                if (category !== 'Other') {
                                  station.category = category;
                                  changed++;
                                }
                              });
                              ['categoryFilter','category'].forEach(function (id) {
                                var select = document.getElementById(id);
                                if (!select) return;
                                var first = select.options[0];
                                select.innerHTML = '';
                                if (id === 'categoryFilter') {
                                  var all = document.createElement('option');
                                  all.value = ''; all.textContent = 'ALL CATEGORIES'; select.appendChild(all);
                                }
                                categoryNames.forEach(function (name) {
                                  var option = document.createElement('option');
                                  option.value = name; option.textContent = name; select.appendChild(option);
                                });
                                if (id === 'category' && first && first.value && categoryNames.indexOf(first.value) >= 0) select.value = first.value;
                              });
                              if (changed > 0 && typeof persist === 'function') persist();
                              render();
                              window.clearInterval(categoryTimer);
                            } catch (e) {
                              if (categoryPasses > 40) window.clearInterval(categoryTimer);
                            }
                          }, 500);
                        })();
                    """.trimIndent(), null)
                    // Build the Spotify-inspired discovery shell around the existing station library.
                    view?.evaluateJavascript("""
                        (function () {
                          if (window.__radioDiscoveryUi) return;
                          var app = document.querySelector('.app');
                          var hero = document.querySelector('.hero');
                          var player = document.querySelector('.player');
                          var collection = document.querySelector('.collection');
                          if (!app || !hero || !player || !collection) {
                            console.error('RADIO discovery UI: required page elements were not found', {app:!!app,hero:!!hero,player:!!player,collection:!!collection});
                            return;
                          }
                          window.__radioDiscoveryUi = true;

                          var style = document.createElement('style');
                          style.textContent = `
                            .app{width:min(94%,2200px)!important;padding:24px 0 145px!important}
                            .top{margin-bottom:22px!important}
                            .radio-nav{display:flex;gap:8px;width:max-content;max-width:100%;padding:7px;margin:0 0 26px;background:#171120;border:1px solid #392747;border-radius:15px}
                            .radio-nav button,.library-tab{border:0;border-radius:10px;padding:12px 22px;background:transparent;color:#ad9bbd;font-weight:750;font-size:15px}
                            .radio-nav button.active,.library-tab.active{background:#a855f7;color:#fff}
                            .radio-view[hidden]{display:none!important}
                            .welcome{padding:clamp(24px,4vw,64px);border-radius:24px;background:linear-gradient(115deg,#3a2053,#21142f 58%,#14101e);border:1px solid #503467}
                            .welcome h1,.page-heading h1{font-size:clamp(34px,5vw,72px);line-height:1.02;margin:12px 0}
                            .welcome h1 span{color:#d8b4fe}.welcome p,.page-heading p{color:#c5b4d3}
                            .home-search{margin:20px 0;padding:17px 20px;border-radius:14px;background:#21172d;border:1px solid #503467;color:#c9b8d6;cursor:pointer}
                            .home-search b{font-size:24px;color:#d8b4fe;margin-right:12px}
                            .home-section{margin:32px 0}.home-section .sectionhead{margin-bottom:14px}
                            .quick-grid,.browse-tiles,.recommendation-grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:13px}
                            .quick-tile,.browse-tile,.recommendation-card{border:1px solid #392747;border-radius:15px;background:#21172d;color:#fff;cursor:pointer;text-align:left;padding:17px;min-width:0}
                            .quick-tile{display:flex;align-items:center;gap:12px;font-weight:750}.quick-tile b{font-size:25px;color:#d8b4fe}
                            .browse-tile{min-height:105px;background:linear-gradient(135deg,var(--tile,#38204c),#171120);font-size:18px;font-weight:800}
                            .browse-tile small,.recommendation-card small{display:block;margin-top:7px;color:#c5b4d3;font-size:12px;font-weight:500}
                            .recommendation-art{height:clamp(85px,10vw,150px);display:grid;place-items:center;border-radius:11px;background:linear-gradient(135deg,#55306f,#171120);font-size:42px;margin-bottom:10px}
                            .recommendation-card strong,.recommendation-card small{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
                            .quick-tile:hover,.browse-tile:hover,.recommendation-card:hover{border-color:#a855f7;background-color:#30213e}
                            .text-action{border:0;background:none;color:#d8b4fe;font-weight:750}
                            .page-heading{padding:16px 0}.filter-row{display:flex;gap:10px;align-items:center}.filter-row .search{flex:1}
                            .station-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px}
                            .library-tabs{display:flex;gap:8px;flex-wrap:wrap;margin:20px 0}
                            .mini-player{position:fixed!important;z-index:30;left:3%;right:3%;bottom:14px;display:flex!important;align-items:center;gap:14px;padding:12px 16px!important;border:1px solid #684b78;border-radius:17px;background:#171120f5;box-shadow:0 12px 50px #000b}
                            .mini-player .artwork,.mini-player .eyebrow,.mini-player>.stop{display:none!important}
                            .mini-player h1{font-size:16px!important;margin:0 0 5px!important;max-width:32vw;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
                            .mini-player .sub,.mini-player .status{font-size:11px}.mini-player .visual{width:clamp(60px,13vw,190px);height:42px;flex:none;margin:0}
                            .mini-player .controls{display:flex;gap:7px;margin:0}.mini-player .btn{margin:0;min-width:40px;padding:9px}
                            .station-grid .station{min-width:0}
                            @media(max-width:760px){.quick-grid,.browse-tiles,.recommendation-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.station-grid{grid-template-columns:1fr}.mini-player .visual{display:none}.radio-nav{width:100%;justify-content:space-around}.radio-nav button{padding:10px 12px}}
                          `;
                          document.head.appendChild(style);

                          var nav=document.createElement('nav');nav.className='radio-nav';
                          nav.innerHTML='<button class="active" data-tab="home">⌂ &nbsp; Home</button><button data-tab="browse">▦ &nbsp; Browse</button><button data-tab="library">♡ &nbsp; Your Library</button>';
                          app.insertBefore(nav,hero);
                          var home=document.createElement('section');home.id='homeView';home.className='radio-view';
                          home.innerHTML='<div class="welcome"><div class="eyebrow">YOUR PERSONAL RADIO SPACE</div><h1>Find your next<br><span>favourite sound.</span></h1><p>Explore thousands of live stations from around the world.</p></div><div class="home-search"><b>⌕</b>Search stations, languages, genres and countries...</div><section class="home-section"><div class="sectionhead"><h2>QUICK ACCESS</h2></div><div class="quick-grid"><button class="quick-tile" data-action="liked"><b>♡</b>Liked stations</button><button class="quick-tile" data-action="recent"><b>◷</b>Recently played</button><button class="quick-tile" data-action="random"><b>⤨</b>Surprise me</button><button class="quick-tile" data-action="all"><b>♫</b>Explore all stations</button></div></section><section class="home-section"><div class="sectionhead"><h2>EXPLORE LANGUAGES</h2></div><div id="radioLanguageTiles" class="browse-tiles"></div></section><section class="home-section"><div class="sectionhead"><h2>FIND YOUR SOUND</h2></div><div id="radioGenreTiles" class="browse-tiles"></div></section><section class="home-section"><div class="sectionhead"><h2>QUICK PICKS FOR YOU</h2></div><div id="radioRecommendations" class="recommendation-grid"></div></section>';
                          app.insertBefore(home,hero);
                          var browse=document.createElement('section');browse.id='browseView';browse.className='radio-view';browse.hidden=true;
                          browse.innerHTML='<div class="page-heading"><div class="eyebrow">EXPLORE THE WORLD OF RADIO</div><h1>Browse stations</h1><p>Find live radio by name, language or category.</p></div>';
                          var library=document.createElement('section');library.id='libraryView';library.className='radio-view';library.hidden=true;
                          library.innerHTML='<div class="page-heading"><div class="eyebrow">YOUR PERSONAL COLLECTION</div><h1>Your Library</h1><p>Your favourite and recently played stations.</p></div><div class="library-tabs"><button class="library-tab active" data-library="liked">Liked stations</button><button class="library-tab" data-library="recent">Recently played</button><button class="library-tab" data-library="all">All stations</button></div><div id="radioLibraryStations" class="station-grid"></div>';
                          app.insertBefore(browse,hero);app.insertBefore(library,hero);
                          browse.appendChild(collection);
                          hero.className='mini-player';hero.parentNode.removeChild(hero);app.appendChild(hero);
                          var search=document.getElementById('search'),filter=document.getElementById('categoryFilter'),fav=document.getElementById('favFilter'),shelf=collection.querySelector('.favorites-shelf'),tools=collection.querySelector('.library-tools'),stationBox=document.getElementById('stations'),add=collection.querySelector('.btn.add');
                          var libraryBox=document.getElementById('radioLibraryStations'),recent=[],activeLibrary='liked';
                          collection.querySelector('.sectionhead').style.display='none';
                          var categoryNames=['Bollywood / Hindi','Malayalam','Tamil','Telugu','Kannada','Punjabi','English / Pop','Rock / Metal','Electronic / Dance','Jazz / Blues','Classical / Instrumental','Country','News / Talk','Sports','Religious / Devotional','Podcasts','Other'];
                          if(filter){filter.innerHTML='<option value="">ALL CATEGORIES</option>'+categoryNames.map(x=>'<option>'+x+'</option>').join('')}
                          var languageNames=['Malayalam','Bollywood / Hindi','Tamil','Telugu','Kannada','Punjabi','English / Pop'];
                          var genreNames=categoryNames.filter(x=>languageNames.indexOf(x)<0&&x!=='Other').slice(0,8);
                          function tiles(id,names){var el=document.getElementById(id);names.forEach(function(n,i){var b=document.createElement('button');b.className='browse-tile';b.style.setProperty('--tile',['#6d3b85','#245d6d','#8b3f57','#3c5f91','#80602e','#4c6e50','#604a8c','#7a3c42'][i%8]);var label=document.createElement('div');label.textContent=n;var small=document.createElement('small');small.textContent='Explore stations';b.append(label,small);b.onclick=function(){showTab('browse');filter.value=n;search.value='';visibleLimit=100;render()};el.appendChild(b)})}
                          tiles('radioLanguageTiles',languageNames);tiles('radioGenreTiles',genreNames);
                          function showTab(name){home.hidden=name!=='home';browse.hidden=name!=='browse';library.hidden=name!=='library';nav.querySelectorAll('button').forEach(function(b){b.classList.toggle('active',b.dataset.tab===name)});if(name==='browse')render();if(name==='library')showLibrary(activeLibrary)}
                          nav.addEventListener('click',function(e){var b=e.target.closest('button[data-tab]');if(b)showTab(b.dataset.tab)});
                          home.querySelector('.home-search').onclick=function(){showTab('browse');search.focus()};
                          home.querySelectorAll('.quick-tile').forEach(function(b){b.onclick=function(){var a=b.dataset.action;if(a==='random'){if(Array.isArray(stations)&&stations.length)playStation(Math.floor(Math.random()*stations.length))}else if(a==='all'){showTab('browse')}else{showTab('library');showLibrary(a)}}});
                          function showLibrary(mode){activeLibrary=mode;library.querySelectorAll('.library-tab').forEach(function(b){b.classList.toggle('active',b.dataset.library===mode)});libraryBox.innerHTML='';if(!Array.isArray(stations))return;var items=stations.map(function(s,i){return {s:s,i:i}});if(mode==='liked')items=items.filter(function(x){return x.s.favorite});else if(mode==='recent')items=recent.slice().reverse().map(function(i){return {s:stations[i],i:i}}).filter(function(x){return x.s});items=items.slice(0,100);if(!items.length){libraryBox.textContent=mode==='recent'?'Stations you play will appear here.':'No liked stations yet. Tap the heart on a station to save it.';return}items.forEach(function(x){var card=document.createElement('div');card.className='station';card.tabIndex=0;var art=document.createElement('div');art.className='station-art';art.textContent='♫';var info=document.createElement('div');info.className='station-info';var name=document.createElement('strong');name.textContent=x.s.name;var cat=document.createElement('small');cat.textContent=x.s.category||'Other';info.append(name,cat);var play=document.createElement('button');play.className='btn small';play.textContent='▶';play.onclick=function(){playStation(x.i)};card.append(art,info,play);card.onclick=function(e){if(e.target!==play)playStation(x.i)};libraryBox.appendChild(card)})}
                          library.addEventListener('click',function(e){var b=e.target.closest('button[data-library]');if(b)showLibrary(b.dataset.library)});
                          var originalPlay=window.playStation;
                          if(typeof originalPlay==='function'){var playbackRequest=0;window.playStation=function(i){if(i<0||i>=stations.length)return;playbackRequest++;var request=playbackRequest;var media=document.getElementById('audio');if(media){try{media.pause();media.removeAttribute('src');media.load()}catch(e){console.warn('RADIO playback reset:',e)}}if(i>=0){recent=recent.filter(function(x){return x!==i});recent.push(i);if(recent.length>40)recent.shift()}originalPlay(i);if(!library.hidden)showLibrary(activeLibrary);window.setTimeout(function(){if(request!==playbackRequest||!media)return;if(media.error)console.warn('RADIO stream failed:',media.error.code)},1200)}}
                          function homePicks(){var holder=document.getElementById('radioRecommendations');if(!holder||!Array.isArray(stations))return;holder.innerHTML='';stations.filter(function(s){return s&&s.url&&s.name&&s.name!=='Unknown station'}).slice(0,8).forEach(function(s){var b=document.createElement('button');b.className='recommendation-card';var art=document.createElement('div');art.className='recommendation-art';art.textContent='♫';var name=document.createElement('strong');name.textContent=s.name;var cat=document.createElement('small');cat.textContent=s.category||'Live radio';b.append(art,name,cat);b.onclick=function(){var i=stations.findIndex(function(x){return x.url===s.url});playStation(i)};holder.appendChild(b)})}
                          try{homePicks()}catch(e){}
                          document.querySelectorAll('.radio-nav button').forEach(function(b){});
                          showTab('home');
                        })();
                    """.trimIndent(), null)
                }
            }
        }
        setContentView(webView, ViewGroup.LayoutParams(-1, -1))

        if (assetExists()) {
            webView.loadUrl("file:///android_asset/RADIO-Neon-Noir-With-67834-Stations%20(1).html")
        } else {
            showMissingAssetScreen()
        }
    }

    private fun assetExists(): Boolean = try {
        assets.open("RADIO-Neon-Noir-With-67834-Stations (1).html").close()
        true
    } catch (_: Exception) {
        false
    }

    private fun showMissingAssetScreen() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setBackgroundColor(Color.rgb(11, 8, 18))
        }
        panel.addView(TextView(this).apply {
            text = "RADIO  •  NEON NOIR"
            textSize = 28f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        panel.addView(TextView(this).apply {
            text = "The web interface is not packaged yet. Add your finished HTML file as:\n\napp/src/main/assets/index.html\n\nThen run the GitHub Actions “Build Radio APK” workflow."
            textSize = 18f
            setTextColor(Color.rgb(216, 180, 254))
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 0)
        })
        setContentView(FrameLayout(this).apply { addView(panel, FrameLayout.LayoutParams(-1, -1)) })
    }

    @Deprecated("Deprecated in Android API; required for WebView file chooser callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == fileChooserRequest) {
            val result = if (resultCode == RESULT_OK) {
                WebChromeClient.FileChooserParams.parseResult(resultCode, data)
            } else null
            fileChooserCallback?.onReceiveValue(result)
            fileChooserCallback = null
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // Let WebView deliver D-pad, Enter/OK, Back and media keys to focused HTML controls.
        return if (::webView.isInitialized && webView.dispatchKeyEvent(event)) true
        else super.onKeyDown(keyCode, event)
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.removeAllViews()
            webView.destroy()
        }
        super.onDestroy()
    }
}
