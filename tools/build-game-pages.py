"""Regenerate the static product pages and their legal documents."""
from pathlib import Path
from html import escape
import json
from urllib.parse import quote

ROOT = Path(__file__).resolve().parents[1]
GAMES = json.loads((ROOT / 'tools/game-pages.json').read_text())
DATE = '2 December 2026'
EMAIL = 'iamajavagod@gmail.com'


def shell(game, page, content):
    slug, name = game['slug'], game['name']
    base = '/' + slug + '/'
    title = name + ' - ' + game['kind'] if page == 'Home' else page + ' - ' + name
    description = game['description'] if page == 'Home' else page + ' for ' + name + ', an offline game by q7apps.'
    content = release_content(game, content)
    suffix = '' if page == 'Home' else ('privacy/' if page == 'Privacy Policy' else 'terms/')
    nav = ''.join('<a href="' + href + '"' + (' aria-current="page"' if label == page else '') + '>' + label + '</a>'
                  for label, href in [('Home', base), ('Privacy Policy', base + 'privacy/'), ('Terms of Service', base + 'terms/')])
    return '''<!doctype html>
<html lang="en"><head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>''' + escape(title) + ''' | q7apps</title>
<meta name="description" content="''' + escape(description, quote=True) + '''">
<meta name="theme-color" content="#000000">
<link rel="canonical" href="https://q7apps.online/''' + slug + '/' + suffix + '''">
<meta property="og:type" content="website"><meta property="og:title" content="''' + escape(title, quote=True) + '''">
<meta property="og:description" content="''' + escape(description, quote=True) + '''">
<meta property="og:image" content="https://q7apps.online/img/games/''' + slug + '''-home.webp">
<link rel="icon" type="image/svg+xml" href="/img/games/''' + slug + '''-mark.svg">
<link rel="stylesheet" href="/style.css"><link rel="stylesheet" href="/games.css">
</head><body class="game-site ''' + slug + '''">
<header class="nav"><div class="nav-in">
<a class="logo game-brand" href="''' + base + '''"><img src="/img/games/''' + slug + '''-mark.svg" alt="" width="32" height="32">''' + name + '''</a>
<nav class="links" aria-label="Main"><a class="hide-sm" href="/#apps">All apps</a><a class="pill small" href="mailto:''' + EMAIL + '?subject=' + quote(name + ' support') + '''">Contact</a></nav>
</div></header>
<nav class="game-tabs" aria-label="''' + name + ''' pages">''' + nav + '''</nav>
''' + content + '''
<footer class="foot"><div class="foot-in"><span>&copy; 2026 q7apps</span><nav aria-label="Footer">
<a href="''' + base + '''">''' + name + '''</a><a href="''' + base + '''privacy/">Privacy Policy</a><a href="''' + base + '''terms/">Terms of Service</a><a href="/imprint/">Imprint</a><a href="/">All apps</a>
</nav></div></footer></body></html>
'''


def release_content(game, content):
    if not game.get('ads'):
        return content
    content=content.replace('with no advertising, in-app purchases or built-in analytics.', 'with interstitial advertising between completed rounds and optional update notifications. There are no in-app purchases or separate gameplay analytics.')
    content=content.replace('It describes the current offline game.', 'It covers version 1.0.0, including Google AdMob advertising and optional Firebase Cloud Messaging notifications. Gameplay itself can be played offline.')
    content=content.replace('No advertising, advertising identifiers, analytics SDKs or automatic crash-reporting service are integrated in the current game.', 'The game integrates Google AdMob, the Google User Messaging Platform (UMP), and Firebase Cloud Messaging. There is no separate Google Analytics or Crashlytics integration. Advertising SDKs may still collect their own interactions and diagnostics as explained below.')
    content=content.replace('<h2>2. Data stored on your device</h2>', '''<h2>Advertising and privacy choices</h2>
<p>Interstitial ads may appear at natural breaks when you leave a completed round. They do not appear during active play, on launch or simply when pausing. We limit opportunities in the game and cap the AdMob unit at one impression per three minutes. Ads require a connection; unavailable ads do not block play.</p>
<p>Google's advertising SDK can collect and share IP addresses (including approximate location derived from IP), advertising and app/device identifiers, ad and app interactions, and diagnostics such as crashes, performance and device information for advertising, measurement and fraud prevention. The app does not request precise or coarse location permission. Advertising data is transmitted using TLS.</p>
<p>Where required, Google's UMP presents a privacy message before ad requests. Your choices determine the permitted ad processing, including personalized, non-personalized or limited ads where supported. Declining personalization does not necessarily mean no ads or no processing: permitted limited processing may still be needed for delivery, security and fraud prevention. When required by UMP, Settings includes Privacy choices to revisit your selection. You may withdraw consent there, and reset or delete your advertising ID in Android settings. Consent is the basis for processing that requires it; permitted security and fraud-prevention processing may rely on legitimate interests or legal obligations. See <a href="https://policies.google.com/technologies/ads">Google's advertising privacy information</a> and <a href="https://policies.google.com/privacy">Google's Privacy Policy</a>.</p>
<h2>Age groups</h2>
<p>Jovibop is intended for players aged 13 and over. A neutral age-group screen offers Under 16, 16–17 and 18 or older; it does not ask for a date of birth. Your selection is saved on your device. Until an age group is chosen, and for Under 16, the game does not initialize its advertising SDK, request advertising consent or subscribe to push notifications. The game remains playable. You can revisit Age group in Settings.</p>
<p>For players aged 16–17, ad requests carry Google's teen age-treatment signal; for adults they use the corresponding unspecified adult treatment. All requested ads are filtered to Google's G content label. Google receives the relevant treatment signal with advertising requests, not a birth date. Changing to Under 16 stops further ad requests, invalidates the loaded ad, and requests notification unsubscription if previously enabled. This does not undo earlier processing.</p>
<h2>Optional notifications</h2>
<p>Notifications are off by default and available after selecting an age group of 16 or older. Enabling Notifications in Settings asks for Android notification permission where required and subscribes the installation to Jovibop update messages through Firebase Cloud Messaging (FCM). FCM processes an installation identifier, registration token, network/device information and delivery metadata to deliver these messages. It does not need your email, contacts, scores or an account with us. We do not upload the score or board to Firebase.</p>
<p>You can switch notifications off in the game or Android settings. The in-game switch disables automatic FCM initialization and requests topic unsubscription and deletion of the FCM token; completing these requests requires a connection. Google retains technical records according to its service retention rules. This optional subscription relies on your consent, which you can withdraw without affecting prior lawful processing. See <a href="https://firebase.google.com/support/privacy">Firebase privacy and retention information</a>. Google Analytics is not enabled for this project.</p>
<h2>2. Data stored on your device</h2>''')
    content=content.replace('We do not sell personal data or share it for targeted advertising.', 'We do not sell personal data ourselves. Google advertising services process and share advertising data as described above; available choices depend on your region and consent. The website itself has no advertising trackers.')
    content=content.replace("This version has no game registration, chat or player uploads, and we do not knowingly collect children's personal data through gameplay.", "The game has no registration, chat or player uploads. Advertising and notification data handling is described above.")
    content=content.replace('No subscription, advertising or in-app purchases are included in this version.', 'This version includes interstitial ads between completed rounds and optional update notifications. There is no subscription or in-app purchase. Ad availability is not guaranteed; declining optional notifications does not prevent gameplay.')
    content=content.replace('explains local saves, optional support correspondence and website server logs.', 'explains local saves, Google advertising and consent, optional Firebase notifications, support correspondence and website server logs.')
    return content.replace('Jovibop', game['name'])


def home(game):
    slug, name = game['slug'], game['name']
    features = ''.join('<article><h3>' + escape(title) + '</h3><p>' + escape(body) + '</p></article>' for title, body in game['features'])
    steps = ''.join('<li>' + escape(text) + '</li>' for text in game['steps'])
    screens = ''.join('<figure><a href="/img/games/' + slug + '-' + scene + '.webp" aria-label="View ' + name + ' ' + label.lower() + ' screenshot full size"><img src="/img/games/' + slug + '-' + scene + '.webp" alt="' + name + ': ' + alt + '" width="780" height="1628" loading="lazy"></a><figcaption>' + label + '</figcaption></figure>'
                      for scene, label, alt in game.get('screens', [('home', 'Main menu', 'main menu with the current game artwork'), ('game', 'In the game', 'gameplay interface from the development build')]))
    return shell(game, 'Home', '''<main>
<section class="game-hero"><div class="game-intro">
<p class="eyebrow">''' + escape(game['kind']) + '''</p>
<h1>''' + name + '''</h1><p class="game-tagline">''' + escape(game['tagline']) + '''</p>
<p class="game-description">''' + escape(game['description']) + '''</p>
<div class="game-facts"><span>Offline play</span><span>20 languages</span><span>No account</span></div>
<div class="game-availability"><strong>Coming soon for Android</strong><p>In development. Not yet available on Google Play.</p></div>
<div class="game-actions"><a class="pill" href="#screens">See the game</a><a class="pill ghost" href="mailto:''' + EMAIL + '?subject=' + quote(name + ' enquiry') + '''">Get in touch</a></div>
</div><div class="game-art" aria-label="''' + name + ''' development preview">
<img class="art-home" src="/img/games/''' + slug + '''-home.webp" alt="''' + name + ''' main menu" width="780" height="1628" fetchpriority="high">
<img class="art-game" src="/img/games/''' + slug + '''-game.webp" alt="''' + name + ''' gameplay preview" width="780" height="1628" loading="eager">
</div></section>
<section class="game-features" aria-label="Game features">''' + features + '''</section>
<section class="game-how"><div><p class="eyebrow">Easy to start</p><h2>How to play</h2></div><ol>''' + steps + '''</ol></section>
<section class="game-screens" id="screens"><div class="section-heading"><h2>A little look inside.</h2><p>Development previews. The release may change.</p></div><div class="screen-gallery">''' + screens + '''</div></section>
<section class="game-details"><h2>Made for a little break.</h2><p>Play without signing in. The current build keeps scores and settings on your device, with no advertising, in-app purchases or built-in analytics.</p><p>Available in English, Russian, Ukrainian, German, French, Italian, Latin American Spanish, Brazilian and European Portuguese, Turkish, Arabic, Hebrew, Georgian, Indonesian, Malay, Vietnamese, Thai, Japanese, Simplified Chinese and Traditional Chinese.</p><p>''' + escape(game['resume']) + '''</p>''' + ('<p>This is a colour game, not a medical vision test. Colour differences may be harder to distinguish on some displays or with some forms of colour-vision deficiency.</p>' if slug == 'tintibop' else '') + '''
<div class="game-actions"><a class="pill ghost" href="/''' + slug + '''/privacy/">Privacy Policy</a><a class="pill ghost" href="/''' + slug + '''/terms/">Terms of Service</a></div></section>
</main>''')


def operator():
    return '<div class="box"><p><strong>Operator and controller</strong><br>q7apps / Lvsmsmch - Andrii Maltsev<br>Feichtner Str. 23<br>83349 Palling, Germany<br><a href="mailto:' + EMAIL + '">' + EMAIL + '</a></p></div>'


def android_privacy(game):
    coins = '''
<p>Red Block Dispatch also supports an optional pack of 30 coins for hints where available. To credit a completed purchase only once, the game keeps a purchase record and coin balance on your device. It uses Google Play to acknowledge or consume a purchase as appropriate. Spent coins and the local wallet are not synced by q7apps across devices.</p>''' if game.get('coin_purchases') else ''
    return '''
<h3>Advertising and privacy choices</h3>
<p>The Android game uses Google AdMob to show interstitial ads between completed rounds. Google can collect and share IP addresses (which can indicate approximate location), advertising and other app or device identifiers, app and ad interactions, and diagnostics such as crash or performance data. These data are used to deliver and measure ads, analyse usage, and detect fraud and abuse. Google and eligible advertising partners may receive data according to your choices and applicable rules.</p>
<p>Google's User Messaging Platform (UMP) checks whether an advertising privacy message is required and stores your advertising choices. In the EEA, UK and Switzerland, use <strong>Settings &gt; Privacy choices</strong> when the option is available to review or change your choices, including withdrawing consent. Declining personalized ads may still allow non-personalized or limited ads where permitted. Android also lets you reset or delete your advertising ID. See <a href="https://policies.google.com/technologies/ads">Google's advertising privacy information</a>.</p>
<h3>Analytics and crash reports</h3>
<p>Google Analytics for Firebase measures how the game is used. It can receive app-instance and advertising identifiers, approximate location derived from IP, device and app details, and events such as sessions, screens viewed, game mode, level, round outcome and score. If you buy an item through Google Play while analytics is enabled, Google Analytics can also record the product, price, currency and quantity.</p>
<p>Firebase Crashlytics helps us diagnose failures. It can receive crash and error reports, stack traces, recent app events, device and app details and installation identifiers. Analytics and Crashlytics reporting are disabled by default. The game enables them when Google's UMP indicates that ad requests are allowed. UMP's status is based on regional requirements and advertising choices. The game currently has no separate Analytics or Crashlytics switch. Removing ads does not itself disable these services.</p>
<h3>Optional notifications</h3>
<p>Firebase Cloud Messaging (FCM) uses a Firebase installation identifier, a registration token and technical delivery information to send game updates when your device allows notifications. On Android 13 and later, Android asks for permission. You can turn notifications off in Android's app settings. The next time the game runs with a connection, it attempts to unsubscribe and delete the FCM registration token. This does not erase the Firebase installation identifier or data already processed.</p>
<h3>Optional purchases</h3>
<p>When available, a one-time Remove Ads purchase disables interstitial ads in this game. Google Play processes the payment and provides the app with product identifiers, purchase status and a purchase token so the app can verify and restore ownership. We do not receive your card or bank details from the game. Google Play handles payment records and refunds under <a href="https://policies.google.com/privacy">Google's Privacy Policy</a>.</p>''' + coins + '''
<h3>Sharing, security and retention</h3>
<p>The game sends the data above to Google services using encrypted connections. We use Firebase reports to understand usage and fix errors. Google processes advertising and payments for the purposes described above. Google describes its processing in <a href="https://policies.google.com/privacy">its Privacy Policy</a> and <a href="https://firebase.google.com/support/privacy">Firebase's privacy and retention information</a>.</p>
<p>Google retains advertising and payment records according to the purpose and its <a href="https://policies.google.com/technologies/retention">retention rules</a>. User-level and event-level analytics data follow the <a href="https://support.google.com/analytics/answer/7667196">Analytics retention settings</a> for the game. Google keeps Crashlytics traces and associated identifiers for 90 days before starting deletion. Firebase keeps installation identifiers used by FCM until a deletion request is made through its API. Turning off notifications stops future delivery after unsubscription, while retained records follow the service rules. Contact us using the email above to ask what can be accessed or deleted. Clearing the app's local storage does not erase records previously sent to Google.</p>'''


def privacy(game):
    name, slug = game.get('privacy_name', game['name']), game['slug']
    mobile = 'android_privacy_date' in game
    updated = game.get('android_privacy_date', game.get('date', DATE))
    scope = 'Core gameplay is available offline. Advertising, Firebase services and purchases need a connection.' if mobile else 'It describes the current offline game.'
    gameplay = ('The game processes gameplay on your device. Saved boards, settings and personal records stay on your device. '
                'The game works without a q7apps account, online leaderboard or cloud saves. Firebase Analytics may receive limited gameplay events as described below.' if mobile else
                'The game processes gameplay on your device. We do not operate a game account, online leaderboard or cloud-save service for this version, and the game does not upload your scores or gameplay history to us. No advertising, advertising identifiers, analytics SDKs or automatic crash-reporting service are integrated in the current game.')
    mobile_sections = android_privacy(game) if mobile else ''
    mobile_bases = ('\n<p>Where consent is required for advertising, accessing information on your device or other processing, Article 6(1)(a) GDPR applies to processing based on that consent. '
                    'We use permitted service diagnostics, security and fraud-prevention data to keep the game reliable and prevent abuse under Article 6(1)(f) where applicable. '
                    'Processing needed to provide an item you purchase comes under Article 6(1)(b). You can withdraw consent for future processing without affecting the lawfulness of processing that already occurred.</p>' if mobile else '')
    advertising_sharing = ('The website has no advertising trackers. Advertising partners may receive data from AdMob as described above.' if mobile else
                           'We do not sell personal data or share it for targeted advertising.')
    children = ('The game has no registration, chat or player uploads. The sections above describe data handled by the Android SDKs. '
                'A parent or guardian may contact us about their child\'s data.' if mobile else
                "This version has no game registration, chat or player uploads, and we do not knowingly collect children's personal data through gameplay. A parent or guardian may contact us about information sent to support.")
    body = '''<main class="doc game-document"><h1>Privacy Policy</h1><p class="meta">''' + escape(name) + ' &middot; Last updated: ' + updated + '''</p>
<p>This policy covers ''' + escape(name) + ' (Android package <code>' + game['package'] + '</code>) and its product pages at <code>q7apps.online/' + slug + '''/</code>. ''' + scope + ''' The other q7apps products have their own policies.</p>
''' + operator() + '''
<h2>1. Playing the game</h2>
<p>''' + gameplay + '''</p>''' + mobile_sections + '''
<h2>2. Data stored on your device</h2>
<p>The game saves ''' + escape(game['local']) + '''. These records are used to remember your preferences, show your personal results and avoid duplicate attempts. They do not contain a player profile, email address or contact list.</p>
<p>''' + escape(game['resume']) + ''' The game does not request access to your contacts, camera, microphone or precise location. Sound and vibration use the corresponding device functions.</p>
<h2>3. Clearing local data</h2>
<p>On Android, you can remove the game's saved data through Settings &gt; Apps &gt; ''' + name + ''' &gt; Storage &gt; Clear storage (wording varies by device). Uninstalling normally removes the app's local data. System backup and restore, if enabled by your device or platform, are controlled by that platform and can restore saved files. Check its backup settings if you also want to remove backup copies.</p>
<p>We cannot retrieve, edit or delete a score stored only on your phone. Clearing storage is irreversible unless you have an applicable system backup.</p>
<h2>4. Contacting support</h2>
<p>If you email us, we receive your email address and the message and attachments you choose to send. We use them to answer your request and investigate the issue. Please do not send passwords, payment details or unnecessary personal information; check screenshots before attaching them.</p>
<p>Email is handled through Gmail, provided by Google, as well as your own email provider. Support messages are retained for as long as needed to resolve the request and for any applicable legal retention or claim periods; information no longer needed is deleted. You can ask us to delete correspondence, subject to those obligations.</p>
<h2>5. Visiting this website</h2>
<p>These pages use no analytics, advertising pixels, cookies, local storage or third-party fonts. Images and styles are served from this site. Our hosting provider, DigitalOcean, processes normal web requests. Server logs can contain your IP address, request time, requested URL, response code, browser information and referring page.</p>
<p>We use these logs to deliver the site, investigate errors and protect against abuse. The current server configuration rotates logs daily and keeps 14 rotated files, so routine logs are normally removed within about 15 days. Relevant records may be kept longer where needed to investigate a security incident or meet a legal obligation. The website has no contact form or public user profiles.</p>
<h2>6. Legal bases and recipients</h2>
<p>For personal data we receive through the website or support, we rely on legitimate interests under Article 6(1)(f) GDPR to operate a secure website and answer enquiries. Article 6(1)(b) applies where necessary to handle a request about our agreement with you, and Article 6(1)(c) where a legal obligation requires processing.</p>''' + mobile_bases + '''
<p>Data is processed by the hosting and email providers needed for those purposes and may be disclosed where lawfully required. ''' + advertising_sharing + ''' Opening an external store link, an email link or another website brings you under that provider's own privacy terms.</p>
<p>Provider processing may take place outside the EEA. Google describes its applicable international transfer safeguards in its <a href="https://policies.google.com/privacy/frameworks">data transfer framework information</a>; DigitalOcean publishes its <a href="https://www.digitalocean.com/legal/privacy-policy">privacy information</a>.</p>
<h2>7. Your rights</h2>
<p>Where the GDPR applies, you may request access, correction, erasure, restriction or portability of personal data we hold, where the relevant conditions are met. You may object to processing based on legitimate interests. Contact <a href="mailto:''' + EMAIL + '">' + EMAIL + '''</a>. We may need proportionate information to verify a request. You may complain to a competent data protection authority; in Bavaria, information is available from <a href="https://www.lda.bayern.de/en/index.html">BayLDA</a>.</p>
<h2>8. Children</h2>
<p>''' + children + ''' We will assess the request and remove information that is no longer needed or must be deleted.</p>
<h2>9. Changes and contact</h2>
<p>Future features that change data handling will need an updated policy. We publish changes here with a revised date and provide any additional notice or consent required by law. Questions: <a href="mailto:''' + EMAIL + '">' + EMAIL + '</a>. Operator details are also available in the <a href="/imprint/">Imprint</a>.</p></main>'
    return shell({**game, 'name': name}, 'Privacy Policy', body)


def terms(game):
    name, slug = game['name'], game['slug']
    return shell(game, 'Terms of Service', '''<main class="doc game-document"><h1>Terms of Service</h1><p class="meta">''' + name + ' &middot; Last updated: ' + game.get('date', DATE) + '''</p>
<p>These terms describe your use of ''' + name + ' (Android package <code>' + game['package'] + '''</code>), an offline game provided by q7apps. They apply to the current game, not to the separate Lunivo or Fret services.</p>
''' + operator() + '''
<h2>1. Using the game</h2>
<p>You may download and play a legitimately obtained copy for your personal, non-commercial use. You receive a limited, non-exclusive licence to use the game; ownership of the game and its original artwork, sounds and code is not transferred. Third-party components remain subject to their own licences. These terms do not remove permissions granted by those licences or by applicable law.</p>
<p>If you are not old enough to agree to these terms under the law where you live, ask a parent or guardian to review them and provide any required permission. This clause does not replace the age rating and parental controls of the store through which you obtain the game.</p>
<h2>2. What the game provides</h2>
<p>''' + escape(game['description']) + ''' The current version works without a game account. Its scores and saved settings are local, not an online ranking. No subscription, advertising or in-app purchases are included in this version. Any future paid feature would be presented separately before a purchase.</p>
''' + ('<p>Tintibop is entertainment, not a medical test, diagnosis or professional assessment of eyesight.</p>' if slug == 'tintibop' else '') + '''
<h2>3. Fair and lawful use</h2>
<p>Do not redistribute the game or its assets without permission, claim that you created it, distribute modified copies as official releases, or use it to infringe another person's rights. Restrictions do not apply where the law or an applicable open-source licence expressly permits an activity. Personal scores have no cash value and do not entitle you to prizes or payments.</p>
<h2>4. Local progress</h2>
<p>''' + escape(game['resume']) + ''' Clearing storage, changing devices, reinstalling or some updates can affect local data. We do not operate an online recovery service for these scores or promise that system backups will restore them. Nothing here limits any remedy you have under mandatory law.</p>
<h2>5. Development, updates and availability</h2>
<p>The website may show development previews before the public release. The product page identifies the current availability; screenshots are not a promise of an unreleased feature or release date. We may improve the game, fix bugs and adjust balancing. Updates are made available through the relevant distribution channel. We do not promise compatibility with every device or uninterrupted availability.</p>
<p>We will provide updates, notices and remedies where required by applicable law. Material changes to these terms will be identified with a new date and any legally required notice. Publication alone does not override consent or other requirements that may apply to changing an existing agreement.</p>
<h2>6. Privacy</h2>
<p>The <a href="/''' + slug + '''/privacy/">Privacy Policy</a> explains local saves, optional support correspondence and website server logs. There is no game account to close. You may stop playing and uninstall the game at any time.</p>
<h2>7. Liability and consumer rights</h2>
<p>We are liable without limitation for intentional misconduct, gross negligence and injury to life, body or health as required by law. Mandatory product liability, statutory consumer rights and any liability that cannot lawfully be excluded or limited remain unaffected. These terms do not disclaim those rights.</p>
<h2>8. Applicable law</h2>
<p>German law applies, subject to mandatory rules. If you are a consumer, this does not deprive you of the mandatory protections of the country where you habitually live. These terms do not require consumers to bring claims exclusively in a German court.</p>
<h2>9. Contact</h2>
<p>Questions or reports about the game: <a href="mailto:''' + EMAIL + '?subject=' + quote(name + ' support') + '">' + EMAIL + '</a>. Please include the game name and, for a technical problem, the app version and device model. Operator details: <a href="/imprint/">Imprint</a>.</p></main>')


MARKS = {
    'planet': '<circle cx="64" cy="64" r="37" fill="#FFD65A"/><path d="M29 56q35-19 70 0M31 77q32-17 64 0" fill="none" stroke="#CB895C" stroke-width="9"/><path d="M41 43q10-11 24-12" stroke="#FFFBF1" stroke-width="6" fill="none" stroke-linecap="round"/>',
    'hex': '<path d="m64 18 40 23v46l-40 23-40-23V41Z" fill="#53C6AB" stroke="#FFF9EA" stroke-width="5"/><path d="m64 31 29 17v33L64 98 35 81V48Z" fill="none" stroke="#AADDC4" stroke-width="4"/>',
    'number': '<rect x="26" y="30" width="76" height="76" rx="17" fill="#082630"/><rect x="26" y="23" width="76" height="76" rx="17" fill="#FFE16B"/><text x="64" y="77" text-anchor="middle" font-family="system-ui,sans-serif" font-size="50" font-weight="800" fill="#103E4A">8</text>',
    'tower': '<rect x="21" y="83" width="86" height="16" rx="4" fill="#69B7CF"/><rect x="26" y="61" width="76" height="16" rx="4" fill="#B49BE2"/><rect x="32" y="39" width="64" height="16" rx="4" fill="#EE9DB7"/><rect x="40" y="17" width="54" height="16" rx="4" fill="#FFB398"/>',
    'dots': ''.join('<circle cx="'+str(x)+'" cy="'+str(y)+'" r="16" fill="'+('#C6F19D' if x==89 and y==89 else '#8A73BF')+'"/>' for x,y in [(39,39),(89,39),(39,89),(89,89)])
}

MARKS.update({
 'pads': ''.join('<rect x="'+str(24+x*23)+'" y="'+str(24+y*23)+'" width="19" height="19" rx="4" fill="'+('#E8FA76'if(x+y)%3==0 else'#798E97')+'"/>'for y in range(4)for x in range(4)),
 'ten':'<rect x="20" y="28" width="88" height="76" rx="17" fill="#FFF2CF"/><text x="64" y="82" text-anchor="middle" font-family="system-ui,sans-serif" font-size="50" font-weight="800" fill="#B54524">10</text>',
 'gradient':'<path d="m64 13 51 51-51 51L13 64Z" fill="#DBA7CF"/><path d="M64 13v102L13 64Z" fill="#76CDE1"/><path d="m13 64 51 51V64Z" fill="#7AA578"/>',
 'dispatch':'<path d="M25 25v77M49 25v28M100 25v77M49 101h28" stroke="#A2BFAE" stroke-width="15" stroke-linecap="round"/><rect x="44" y="62" width="47" height="22" rx="4" fill="#F77066"/><path d="m74 68 6 5-6 5" fill="none" stroke="#FFF" stroke-width="3"/>',
 'trace':'<path d="m26 82 35-56 43 26-21 52-57-22" stroke="#FFB981" fill="none" stroke-width="5"/>'+''.join('<circle cx="'+str(x)+'" cy="'+str(y)+'" r="7" fill="#EEF5FD"/>'for x,y in[(26,82),(61,26),(104,52),(83,104)])
})

for game in GAMES:
    base = ROOT / game['slug']
    for sub, content in [('', home(game)), ('privacy', privacy(game)), ('terms', terms(game))]:
        path = base / sub / 'index.html';path.parent.mkdir(parents=True, exist_ok=True);path.write_text(content)
    (ROOT / 'img/games' / (game['slug']+'-mark.svg')).write_text('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 128 128"><rect width="128" height="128" rx="30" fill="'+game['background']+'"/>'+MARKS[game['symbol']]+'</svg>\n')
print('Generated',len(GAMES),'product pages, policies, terms and web marks.')
