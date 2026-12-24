export const SITE = {
    name: "ToptStudio",
    product: "WebServer-Android",
    handle: "@toptstudio",
    repoUrl: "https://github.com/toptstudio/WebServer-Android",
    releasesUrl: "https://github.com/toptstudio/WebServer-Android/releases",
    issuesUrl: "https://github.com/toptstudio/WebServer-Android/issues",
    contactEmail: "postmaster@toptstudio.xyz",
    websiteUrl: "https://www.toptstudio.xyz/",
    license: "MIT",
    iconUrl: "assets/android-app-icon.png",
};
export const NAV_LINKS = [
    { label: "Feed", href: "#feed" },
    { label: "Install", href: "#install" },
    { label: "Server", href: "#server-setup" },
    { label: "Fix", href: "#fix" },
    { label: "FAQ", href: "#faq" },
];
export const MOBILE_TABS = [
    { label: "Feed", href: "#feed", icon: "rss" },
    { label: "Install", href: "#install", icon: "download" },
    { label: "Server", href: "#server-setup", icon: "server" },
    { label: "Fix", href: "#fix", icon: "wrench" },
    { label: "FAQ", href: "#faq", icon: "help" },
];
export const PRODUCT_FACTS = [
    { label: "Version", value: "1.0.0" },
    { label: "APK size", value: "< 0.5 MB" },
    { label: "Requires", value: "Android 5.0+" },
    { label: "Licence", value: "MIT" },
    { label: "Updated", value: "30 Jun 2026" },
];
export const EDITIONS = [
    {
        id: "offline",
        name: "Offline",
        version: "v1.0.0",
        tagline: "Local network only.",
        description: "Turns the phone into an HTTP or HTTPS server on Wi-Fi, a hotspot or USB tethering. No internet connection is needed.",
        fit: "Built for offline sharing, classrooms, events and closed networks.",
        mediaKey: "section_1",
        coverUrl: "https://material-image.website.xin/5327380653223963/WSG20261223212231000001/553ee920-c7fc-4bba-bae2-b04502d30f5c.webp",
        coverUrlLight: "https://material-image.website.xin/5327380653223963/WSG20261223212231000001/577605a6-3e8d-4b77-a1e5-2bdb2b7b716f.webp",
        mediaAlt: "Cyberpunk cover showing the Offline edition with local hosting and no-internet access",
        downloadLabel: "Download Offline APK",
        downloadUrl: "https://github.com/toptstudio/WebServer-Android/releases/download/v1.0.0/WebServer-v1.0.0.apk",
    },
    {
        id: "online",
        name: "Online",
        version: "v9.9.9 beta",
        tagline: "Adds a tunnel.",
        description: "Includes everything in the Offline edition and adds optional tunnel exposure for remote access. The tunnel stays off until you enable it.",
        fit: "Built for remote demos, field support and sharing outside the local network.",
        mediaKey: "section_2",
        coverUrl: "https://material-image.website.xin/5327380653223963/WSG20261223212231000001/38daa6e2-50fe-48f9-8bf7-91a1c6b8ecf5.webp",
        coverUrlLight: "https://material-image.website.xin/5327380653223963/WSG20261223212231000001/c2563a6f-ba9b-4c4b-86f7-0a0e196e3a60.webp",
        mediaAlt: "Cyberpunk cover showing the Online edition with remote access and cloud connectivity",
        downloadLabel: "Download Online APK",
        downloadUrl: "https://github.com/toptstudio/WebServer-Android/releases/download/v9.9.9-beta.1/WebServer-Online-Mode.apk",
    },
];
export const HIGHLIGHTS = [
    { label: "Install APK", target: "install", icon: "download" },
    { label: "Start server", target: "server-setup", icon: "terminal" },
    { label: "Hotspot mode", target: "network-modes", icon: "wifi" },
    { label: "Find servers", target: "server-setup", icon: "radar" },
    { label: "Secure and HTTPS", target: "secure", icon: "shield" },
    { label: "Permissions", target: "permissions", icon: "key" },
    { label: "Fix an issue", target: "troubleshooting", icon: "wrench" },
    { label: "Compare apps", target: "compare", icon: "scale" },
];
export const FEED_FILTERS = [
    "All",
    "Release",
    "Install",
    "Setup",
    "Network",
    "Safety",
    "Tips",
];
export const FEED_POSTS = [
    {
        id: "install",
        kind: "install",
        tags: ["Install", "Safety"],
        pinned: true,
        title: "Install WebServer-Android in six steps.",
        body: "A sideloaded APK needs one extra permission and one Play Protect click. After that, the app is ready to serve.",
        meta: "Pinned guide",
    },
    {
        id: "server-setup",
        kind: "server",
        tags: ["Setup", "Network"],
        title: "Start the server, then open it from another device.",
        body: "The app shows the address to use. Pick the network mode that matches how the devices are connected.",
        meta: "Setup guide",
    },
    {
        id: "secure",
        kind: "secure",
        tags: ["Safety", "Setup"],
        title: "Public mode is read-only. Secure mode unlocks changes.",
        body: "Anyone on the network can browse and download. Adding a username and password adds remote management from the browser.",
        meta: "Security",
    },
    {
        id: "permissions",
        kind: "permissions",
        tags: ["Safety", "Install"],
        title: "What each permission is for.",
        body: "Android asks for storage, notifications and network access. Here is the reason for each request and which ones are optional.",
        meta: "Reference",
    },
    {
        id: "screenshots",
        kind: "screenshots",
        tags: ["Tips"],
        title: "Inside the app, dark and light.",
        body: "Real screens from the current build. Tap any screen to enlarge it.",
        meta: "Gallery",
    },
    {
        id: "release",
        kind: "release",
        tags: ["Release", "Tips"],
        title: "Version 1.0.0, and what comes next.",
        body: "The current release focuses on local file serving, streaming and browser management. The roadmap lists what is planned, not what is shipped.",
        meta: "30 Jun 2026",
    },
    {
        id: "usecases",
        kind: "usecases",
        tags: ["Tips"],
        title: "Seven ways people use a phone as a server.",
        body: "A spare phone on Wi-Fi or a hotspot can replace a USB cable, a cloud upload, or a laptop for the afternoon.",
        meta: "Field notes",
    },
    {
        id: "capabilities",
        kind: "capabilities",
        tags: ["Release", "Tips"],
        title: "Everything in under half a megabyte.",
        body: "Pure Java sockets, no external libraries. These are the parts that matter when you are serving files from a pocket.",
        meta: "Reference",
    },
];
export const INSTALL_STEPS = [
    {
        id: "install-download",
        title: "Get the right APK",
        detail: "Choose Offline or Online from the download section. Both editions are published on the official GitHub Releases page.",
    },
    {
        id: "install-open",
        title: "Open the APK and allow this source",
        detail: "Android may ask you to allow installs from the app you used to open the file. Allow it for that one step.",
    },
    {
        id: "install-protect",
        title: "Pass the Play Protect prompt",
        detail: "If Play Protect warns, tap More details, then Install anyway. The app is open source and is not distributed through an app store.",
    },
    {
        id: "install-storage",
        title: "Grant folder access",
        detail: "Use the Android picker to choose the folder you want to share. Android 11 and newer can use the system picker; all-files access is optional.",
    },
    {
        id: "install-notify",
        title: "Allow notifications",
        detail: "The foreground service shows a persistent notification so Android keeps the server alive when the app is in the background.",
    },
    {
        id: "install-openapp",
        title: "Open WebServer-Android",
        detail: "The main screen shows the folder, port and Start Server button. Continue to the setup post to start serving.",
    },
];
export const INSTALL_NOTE = "On Android 13 to 16, notification permission is requested on first launch. The storage picker appears when you choose a folder.";
export const SERVER_STEPS = [
    {
        id: "server-pick",
        title: "Pick a folder",
        detail: "Tap Change and choose the folder to share. Everything inside it appears in the browser.",
    },
    {
        id: "server-port",
        title: "Set the port",
        detail: "The default is 9999. Ports 80 and 443 need a rooted device; the app can forward them when root is available.",
    },
    {
        id: "server-start",
        title: "Tap Start Server",
        detail: "The app displays the Wi-Fi IP and, if a hotspot is active, the hotspot IP on the main screen.",
    },
    {
        id: "server-open",
        title: "Open the address on another device",
        detail: "Enter the shown IP and port in a browser, for example http://192.168.1.100:9999.",
    },
    {
        id: "server-find",
        title: "No IP on hand? Use Find Servers",
        detail: "mDNS discovery lists nearby servers, and Find Servers probes the local subnet when multicast is blocked.",
    },
];
export const NETWORK_MODES = [
    {
        id: "wifi",
        label: "Wi-Fi",
        detail: "Both devices join the same router. If the router isolates clients, turn off AP isolation or client isolation.",
        hint: "http://192.168.1.100:9999",
    },
    {
        id: "hotspot",
        label: "Hotspot",
        detail: "Start a hotspot on the server phone. Other devices join it and use the gateway IP. No router or internet connection is needed.",
        hint: "http://192.168.43.1:9999",
    },
    {
        id: "usb",
        label: "USB tethering",
        detail: "Share the connection over USB. Use the tethering interface IP shown in the app on the other device.",
        hint: "http://<tether-ip>:9999",
    },
];
export const NETWORK_NOTE = "mDNS can be blocked on some hotspots. Find Servers probes the subnet instead, or enter the IP manually.";
export const SECURE_POINTS = [
    {
        id: "secure-public",
        title: "Public mode",
        detail: "Read-only. Browse folders, preview images, play media, download files and stream a whole folder as a ZIP.",
    },
    {
        id: "secure-managed",
        title: "Secure mode",
        detail: "Tap SECURE in the app and set a username and password. The browser then shows Delete, Rename, Upload and Create folder.",
    },
    {
        id: "secure-https",
        title: "HTTPS",
        detail: "Toggle HTTPS on the main screen. The built-in self-signed certificate makes browsers show a warning; continue with Advanced, then Proceed.",
    },
];
export const PERMISSIONS = [
    {
        permission: "INTERNET",
        status: "Required",
        reason: "Runs the web server and accepts incoming connections.",
    },
    {
        permission: "FOREGROUND_SERVICE",
        status: "Required",
        reason: "Keeps the server running in the background with an ongoing notification.",
    },
    {
        permission: "POST_NOTIFICATIONS",
        status: "Android 13+",
        reason: "Shows server status and discovery alerts. No other notifications are sent.",
    },
    {
        permission: "ACCESS_WIFI_STATE, CHANGE_WIFI_MULTICAST_STATE",
        status: "Discovery",
        reason: "Needed for mDNS discovery on the local network.",
    },
    {
        permission: "NEARBY_WIFI_DEVICES",
        status: "Android 12+",
        reason: "Modern access to Wi-Fi information for mDNS discovery.",
    },
    {
        permission: "ACCESS_COARSE_LOCATION",
        status: "Android 8 to 12",
        reason: "Wi-Fi scanning for mDNS discovery. The app does not use GPS.",
    },
    {
        permission: "MANAGE_EXTERNAL_STORAGE",
        status: "Optional",
        reason: "Full file access. Not needed when the system picker is used.",
    },
    {
        permission: "RECEIVE_BOOT_COMPLETED",
        status: "Optional",
        reason: "Auto-start after reboot, only when enabled in the app settings.",
    },
    {
        permission: "WRITE_EXTERNAL_STORAGE",
        status: "Legacy",
        reason: "For devices before Android 10. Not used on newer versions.",
    },
];
export const PRIVACY_NOTE = "No analytics, no tracking and no cloud services. Traffic stays on the local network unless the tunnel in the Online edition is explicitly enabled.";
const SHOT_BASE = "https://raw.githubusercontent.com/toptstudio/WebServer-Android/Offline-Mode/docs/screenshots/";
export const SCREENSHOTS = [
    {
        file: "12_DD.webp",
        alt: "Dark main screen showing the shared folder, port and Start Server control",
        caption: "Main screen, dark",
        theme: "dark",
    },
    {
        file: "13_WW.webp",
        alt: "Light main screen showing the shared folder, port and Start Server control",
        caption: "Main screen, light",
        theme: "light",
    },
    {
        file: "16_DD.webp",
        alt: "Dark permission screen for choosing folder access",
        caption: "Folder permission, dark",
        theme: "dark",
    },
    {
        file: "17_WW.webp",
        alt: "Light permission screen for choosing folder access",
        caption: "Folder permission, light",
        theme: "light",
    },
    {
        file: "20_DD.webp",
        alt: "Dark secure mode dialog for setting a username and password",
        caption: "Secure mode dialog, dark",
        theme: "dark",
    },
    {
        file: "21_WW.webp",
        alt: "Light secure mode dialog for setting a username and password",
        caption: "Secure mode dialog, light",
        theme: "light",
    },
    {
        file: "22_DD.webp",
        alt: "Dark Find Servers list showing nearby WebServer instances",
        caption: "Find Servers, dark",
        theme: "dark",
    },
    {
        file: "23_WW.webp",
        alt: "Light Find Servers list showing nearby WebServer instances",
        caption: "Find Servers, light",
        theme: "light",
    },
    {
        file: "24_DD.webp",
        alt: "Dark browser file manager with folder download and action controls",
        caption: "Browser file manager, dark",
        theme: "dark",
    },
    {
        file: "25_WW.webp",
        alt: "Light browser file manager with folder download and action controls",
        caption: "Browser file manager, light",
        theme: "light",
    },
    {
        file: "26_DD.webp",
        alt: "Dark main screen while the server is running",
        caption: "Server running, dark",
        theme: "dark",
    },
    {
        file: "27_WW.webp",
        alt: "Light main screen while the server is running",
        caption: "Server running, light",
        theme: "light",
    },
];
export const screenshotUrl = (file) => `${SHOT_BASE}${file}`;
export const RELEASE_HIGHLIGHTS = [
    "Resumable uploads in 10 MB chunks with a progress manifest on the SD card.",
    "Files tested up to 100 GB, bypassing the 4 GB file limit on FAT32 storage.",
    "4K video, FLAC and WAV audio, and image preview in the browser.",
    "Static HTML, CSS and JavaScript hosting with relative paths kept intact.",
    "mDNS discovery, one-tap browser open and notifications for new servers.",
    "Built-in HTTPS with a self-signed certificate, toggled from the main screen.",
];
export const ROADMAP = [
    "WebDAV support",
    "Upload speed limiter",
    "Theme customisation",
    "Further tunnel refinements",
];
export const USE_CASES = [
    {
        audience: "Travellers and nomads",
        text: "Share photos and documents over a hotspot in places with no network.",
    },
    {
        audience: "Developers and QA",
        text: "Open a build on a real phone from a tablet or laptop on the same network.",
    },
    {
        audience: "Gamers",
        text: "Host ROMs and APKs for friends to download in the browser.",
    },
    {
        audience: "Students and teachers",
        text: "Distribute lecture notes and assignments to a classroom offline.",
    },
    {
        audience: "Content creators",
        text: "Hand raw 4K footage to an editing team on set.",
    },
    {
        audience: "Smart home and IoT",
        text: "Turn an old phone into a local dashboard or control panel.",
    },
    {
        audience: "Offline documentation",
        text: "Keep manuals and wikis reachable without an internet connection.",
    },
];
export const CAPABILITY_GROUPS = [
    {
        title: "Upload engine",
        items: [
            "Resumable uploads in 10 MB chunks",
            "Progress manifest survives a restart",
            "Duplicate checks with SHA-256 and sample slices",
        ],
    },
    {
        title: "Streaming",
        items: [
            "4K video in modern browsers",
            "FLAC, WAV, AAC and Opus audio",
            "Image preview for common formats",
        ],
    },
    {
        title: "Hosting",
        items: [
            "Static HTML, CSS and JavaScript",
            "Relative paths stay intact",
            "Whole folder as a streaming ZIP",
        ],
    },
    {
        title: "Discovery",
        items: [
            "mDNS advertising and browsing",
            "Find Servers subnet probe",
            "Notifications when a server appears",
        ],
    },
    {
        title: "Networks",
        items: [
            "Wi-Fi, hotspot and USB tethering",
            "Works with no internet connection",
            "Hotspot gateway access",
        ],
    },
    {
        title: "Performance",
        items: [
            "Buffers adapt from 64 KB to 4 MB",
            "High-speed mode reduces latency",
            "Connection count capped at 20",
        ],
    },
    {
        title: "Security",
        items: [
            "Basic HTTP authentication",
            "Self-signed HTTPS built in",
            "Root port forwarding for 80 and 443",
        ],
    },
    {
        title: "Interface",
        items: [
            "Dark and light themes",
            "Browser UI for phones and desktops",
            "Read-only public mode by default",
        ],
    },
];
export const TROUBLESHOOTING = [
    {
        id: "fix-access",
        title: "Cannot access the server from another device",
        checks: [
            "Confirm both devices are on the same Wi-Fi network or the same hotspot.",
            "Turn off AP isolation or client isolation in the router settings.",
            "Disable VPNs and temporary firewalls for the test.",
            "Use the IP shown on the main screen, not the phone's public address.",
        ],
    },
    {
        id: "fix-mdns",
        title: "Find Servers and mDNS do not show a server",
        checks: [
            "Some hotspots block multicast traffic. Use Find Servers, which probes the subnet directly.",
            "Enter the IP and port manually in the browser.",
            "Make sure both devices are on the same subnet.",
        ],
    },
    {
        id: "fix-upload",
        title: "A large upload fails",
        checks: [
            "Enable Chunks Mode in the browser UI before the upload starts.",
            "Check that the SD card or internal storage has room for temporary chunks.",
            "Retry the upload; completed chunks are kept.",
        ],
    },
    {
        id: "fix-https",
        title: "HTTPS shows Not secure",
        checks: [
            "This is expected with the built-in self-signed certificate.",
            "Open Advanced, then Proceed to the site.",
            "Switch back to HTTP if you do not need encryption.",
        ],
    },
    {
        id: "fix-minimise",
        title: "The app closes when it is minimized",
        checks: [
            "Allow notifications for the foreground service.",
            "Keep the persistent server notification visible.",
            "Exempt the app from battery optimisation in Android settings.",
        ],
    },
];
export const FAQ_CATEGORIES = [
    "Install",
    "Editions",
    "Networking",
    "Features",
    "Files",
    "Other",
];
export const FAQS = [
    {
        id: "faq-editions",
        category: "Editions",
        question: "What is the difference between Offline and Online?",
        answer: "Offline works only on your local network with no internet connection. Online includes the same local features and adds optional tunnel exposure. The tunnel stays off until you enable it, so both editions work offline.",
    },
    {
        id: "faq-install-versions",
        category: "Install",
        question: "How do I install the APK on Android 13, 14, 15 or 16?",
        answer: "Download the APK from Releases. If Play Protect warns, tap More details, then Install anyway. On Android 11 and newer the app uses the system picker when you choose a folder. Allow notifications when asked.",
    },
    {
        id: "faq-no-wifi",
        category: "Networking",
        question: "Can I use the Offline edition without Wi-Fi?",
        answer: "Yes. Start a hotspot on the phone and have the other device join it. Open the gateway IP shown in the app, usually in the 192.168.x.x range. No router or internet connection is needed.",
    },
    {
        id: "faq-online-offline",
        category: "Editions",
        question: "Does the Online edition still work offline?",
        answer: "Yes. Online is a superset. When the tunnel is disabled it serves only on the local network.",
    },
    {
        id: "faq-https",
        category: "Features",
        question: "Does it support HTTPS?",
        answer: "Yes. A self-signed certificate is built in. Toggle HTTPS on the main screen and use https:// in the browser. Browsers warn about the self-signed certificate; continue with Advanced, then Proceed.",
    },
    {
        id: "faq-free",
        category: "Other",
        question: "Is the app free?",
        answer: "Yes. WebServer-Android is free and open source under the MIT License, with no ads, no in-app purchases and no paid tier.",
    },
    {
        id: "faq-port",
        category: "Networking",
        question: "How do I change the port?",
        answer: "Use the Port field on the main screen and restart the server. The default is 9999. Rooted devices can use ports 80 or 443.",
    },
    {
        id: "faq-size",
        category: "Files",
        question: "What is the maximum file size I can share?",
        answer: "There is no artificial limit in the app. Files up to 100 GB have been tested, and chunked uploads avoid the 4 GB limit of FAT32 storage.",
    },
    {
        id: "faq-ip",
        category: "Networking",
        question: "How do I find the IP address of the server?",
        answer: "Start the server. The main screen shows the Wi-Fi IP and the hotspot IP when a hotspot is active. Use the IP and port together in the other device's browser.",
    },
    {
        id: "faq-4k",
        category: "Features",
        question: "Can I stream 4K video?",
        answer: "Yes, when the network and the browser codec support it. Modern browsers play common formats directly from the built-in file view.",
    },
    {
        id: "faq-crash",
        category: "Files",
        question: "What happens if the app crashes during a large upload?",
        answer: "Chunk files stay on the SD card. Restart the server and retry the upload; it resumes from the last completed chunk.",
    },
    {
        id: "faq-uninstall",
        category: "Install",
        question: "How do I uninstall the app?",
        answer: "Uninstall it like any Android app in Settings, Apps. Your files are not removed.",
    },
    {
        id: "faq-battery",
        category: "Other",
        question: "Does the app drain the battery?",
        answer: "It uses CPU while it is serving a request. Idle use is minimal. Battery optimisation settings may still stop background services on some phones, so keep the foreground notification enabled.",
    },
    {
        id: "faq-share-apk",
        category: "Other",
        question: "Can I share the APK with friends?",
        answer: "Yes. Use the Share button in the app, or host the APK file with the server and download it from the other device's browser.",
    },
    {
        id: "faq-concept",
        category: "Other",
        question: "What does phone as a web server mean?",
        answer: "It means using an Android device as a small HTTP server for files, static sites and local services, without a cloud host.",
    },
    {
        id: "faq-homelab",
        category: "Other",
        question: "Can I use it for a small homelab?",
        answer: "Yes. An old phone on the same network can serve dashboards, documentation or a static site while using little power.",
    },
    {
        id: "faq-resume",
        category: "Files",
        question: "How does resumable upload work?",
        answer: "Files are split into 10 MB chunks. A progress manifest records what has arrived, so only missing chunks are sent again. Chunks are checked before the final file is assembled.",
    },
    {
        id: "faq-duplicates",
        category: "Files",
        question: "How are duplicate files detected?",
        answer: "The app hashes files with SHA-256. For large files it samples three slices for a quick match instead of reading the whole file first.",
    },
];
export const COMPARISON_CHECKED = "23 Dec 2026";
export const COMPARISON_COLUMNS = [
    {
        id: "toptstudio",
        name: "WebServer-Android",
        developer: "ToptStudio, this app",
        sourceLabel: "WebServer-Android on GitHub",
        sourceUrl: SITE.repoUrl,
    },
    {
        id: "ksweb",
        name: "KSWEB",
        developer: "Денис Корнев",
        sourceLabel: "KSWEB on Google Play",
        sourceUrl: "https://play.google.com/store/apps/details?id=ru.kslabs.ksweb",
    },
    {
        id: "awebserver",
        name: "AWebServer",
        developer: "kryz",
        sourceLabel: "AWebServer on Google Play",
        sourceUrl: "https://play.google.com/store/apps/details?id=com.sylkat.apache",
    },
    {
        id: "localhostlite",
        name: "Localhost Lite",
        developer: "MFA Projects",
        sourceLabel: "Localhost Lite on Google Play",
        sourceUrl: "https://play.google.com/store/apps/details?id=com.mfa.localhostlite",
    },
];
export const COMPARISON_ROWS = [
    {
        feature: "Main focus",
        values: {
            toptstudio: "File serving, media streaming and static hosting",
            ksweb: "PHP and MySQL development suite",
            awebserver: "Apache, PHP and MariaDB environment",
            localhostlite: "Simple local HTTP file server",
        },
    },
    {
        feature: "Price model",
        values: {
            toptstudio: "Free, MIT licence",
            ksweb: "5-day trial, in-app purchases",
            awebserver: "Contains ads, in-app purchases",
            localhostlite: "Contains ads, in-app purchases, 1 coin per active server hour",
        },
    },
    {
        feature: "PHP and database support",
        values: {
            toptstudio: "Not included",
            ksweb: "PHP, MySQL and MariaDB",
            awebserver: "Apache, PHP and MariaDB",
            localhostlite: "Not listed",
        },
    },
    {
        feature: "Built-in HTTPS",
        values: {
            toptstudio: "Yes, self-signed certificate",
            ksweb: "Not listed",
            awebserver: "Yes, Apache SSL options",
            localhostlite: "No, HTTP only",
        },
    },
    {
        feature: "Resumable browser uploads",
        values: {
            toptstudio: "Yes, 10 MB chunks",
            ksweb: "Not listed for the web interface",
            awebserver: "Not listed",
            localhostlite: "Not listed",
        },
    },
    {
        feature: "mDNS discovery and Find Servers",
        values: {
            toptstudio: "Yes",
            ksweb: "Not listed",
            awebserver: "Not listed",
            localhostlite: "Not listed",
        },
    },
    {
        feature: "Folder download as ZIP",
        values: {
            toptstudio: "Yes",
            ksweb: "Not listed",
            awebserver: "Not listed",
            localhostlite: "Not listed",
        },
    },
    {
        feature: "Access control options",
        values: {
            toptstudio: "Basic auth for file management",
            ksweb: "Not listed",
            awebserver: "Apache auth options",
            localhostlite: "Not listed",
        },
    },
    {
        feature: "Android version support",
        values: {
            toptstudio: "Android 5.0+",
            ksweb: "Not stated on the listing",
            awebserver: "Android 4 and above",
            localhostlite: "Not stated on the listing",
        },
    },
    {
        feature: "Privacy and data handling",
        values: {
            toptstudio: "No ads, no analytics, no tracking",
            ksweb: "No data collected or shared (Play form)",
            awebserver: "May share app info, performance and device IDs (Play form)",
            localhostlite: "May collect app info, performance and device IDs (Play form)",
        },
    },
];
export const COMPARISON_NOTE = '"Not listed" means the official listing does not mention the item, not that the app lacks it. Listings can change.';
