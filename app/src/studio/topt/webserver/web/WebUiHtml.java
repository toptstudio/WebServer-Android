package studio.topt.webserver.web;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import studio.topt.webserver.server.ServerHandler;
import studio.topt.webserver.storage.StorageItem;
import studio.topt.webserver.util.UrlUtils;

public class WebUiHtml {
  private static final String FRAG_HEAD =
      "<!DOCTYPE html> <html lang=\"en\"> <head> <meta charset=\"UTF-8\"> <meta name=\"viewport\""
          + " content=\"width=device-width,initial-scale=1,viewport-fit=cover\"> <meta"
          + " http-equiv=\"Cache-Control\" content=\"no-store, no-cache, must-revalidate\"> <meta"
          + " http-equiv=\"Pragma\" content=\"no-cache\"> <meta http-equiv=\"Expires\""
          + " content=\"0\"> <meta name=\"theme-color\" content=\"#121212\"> <script>"
          + " (function(){\n"
          + "var t='';\n"
          + "try{t=window.localStorage.getItem('ws_theme')||'';}catch(storageError){}\n"
          + "if(t!=='dark'&&t!=='light')t=(window.matchMedia&&window.matchMedia('(prefers-color-scheme:"
          + " dark)').matches)?'dark':'light';\n"
          + "if(t==='dark'){document.documentElement.classList.add('dark');document.documentElement.style.colorScheme='dark';}\n"
          + "else{document.documentElement.style.colorScheme='light';}\n"
          + "var m=document.querySelector('meta[name=\"theme-color\"]');\n"
          + "if(m)m.setAttribute('content',t==='dark'?'#121212':'#f8fafd');\n"
          + "})(); </script> <title>Web Server</title> <link rel=\"icon\" type=\"image/png\""
          + " href=\"/favicon.ico\"> <style>";
  private static final String FRAG_TOP =
      " </style> </head> <body> <div id=\"root\"> <div class=\"flex h-screen flex-col"
          + " overflow-hidden bg-background\" id=\"app\"> <div class=\"panel-overlay\""
          + " id=\"panelOverlay\"></div> <div class=\"details-panel\" id=\"detailsPanel\"> <div"
          + " class=\"panel-header\"> <h3 id=\"panelTitle\">Details</h3> <button"
          + " id=\"panelCloseBtn\" aria-label=\"Close details\"> "
          + WebIcons.PANEL_CLOSE_BTN
          + " </button> </div> <div class=\"panel-body\" id=\"panelBody\"></div> <div"
          + " class=\"panel-actions\" id=\"panelActions\"></div> </div> <div"
          + " class=\"sidebar-overlay\" id=\"sidebarOverlay\"></div> <header class=\"header-wrap\""
          + " id=\"mainHeader\"> <button class=\"menu-toggle\" id=\"menuToggle\" type=\"button\""
          + " aria-label=\"Open navigation menu\" title=\"Open navigation menu\"> "
          + WebIcons.MENU_TOGGLE
          + " </button> <div class=\"relative new-action-wrap\" style=\"display:none;\""
          + " aria-hidden=\"true\" inert> <button class=\"new-btn\" id=\"newBtn\" type=\"button\""
          + " style=\"display:none;\" disabled=\"disabled\" aria-label=\"Create or upload files\""
          + " title=\"Create or upload files\" aria-haspopup=\"menu\" aria-expanded=\"false\"> "
          + WebIcons.NEW_BTN
          + " </button> <div class=\"dropdown-menu hidden\" id=\"newDropdown\" role=\"menu\""
          + " aria-hidden=\"true\"> <button class=\"dropdown-item\" data-action=\"folder\"> "
          + WebIcons.ACTION_FOLDER
          + " <span>New Folder</span> </button> <button class=\"dropdown-item\""
          + " data-action=\"text\"> "
          + WebIcons.ACTION_TEXT
          + " <span>New Text File</span> </button> <button class=\"dropdown-item\""
          + " data-action=\"upload\"> "
          + WebIcons.ACTION_UPLOAD
          + " <span>Upload File</span> </button> <div class=\"dropdown-divider\"></div> <button"
          + " class=\"dropdown-item\" data-action=\"chunked\"> "
          + WebIcons.ACTION_CHUNKED
          + " <span>Chunked Upload</span> </button> </div> </div> <div class=\"search-wrap\"> "
          + WebIcons.SEARCH_ICON
          + " <input type=\"text\" placeholder=\"Search in Server\" aria-label=\"Search in Server\""
          + " id=\"searchInput\"> </div> <div class=\"header-controls\"> <button"
          + " class=\"unlock-btn\" id=\"unlockBtn\" type=\"button\" style=\"display:none;\""
          + " aria-label=\"Unlock Secure Mode\"> <svg viewBox=\"0 0 24 24\" width=\"16\""
          + " height=\"16\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\""
          + " stroke-linecap=\"round\" stroke-linejoin=\"round\"><rect x=\"3\" y=\"10\""
          + " width=\"18\" height=\"11\" rx=\"2\"/><path d=\"M7 10V7a5 5 0 0 1 10 0\"/></svg> <span"
          + " id=\"unlockBtnLabel\">Unlock</span> </button> <button class=\"theme-toggle\""
          + " id=\"themeToggle\" aria-label=\"Toggle theme\"> "
          + WebIcons.THEME_TOGGLE
          + " </button> <button class=\"sort-order-btn\" id=\"sortOrderBtn\" aria-label=\"Sort"
          + " order\" title=\"Sorted by name (asc)\"> "
          + WebIcons.SORT_ORDER_BTN
          + " </button> <div class=\"view-toggle ml-2\"> <button class=\"active\""
          + " id=\"gridViewBtn\" aria-label=\"Grid view\" aria-pressed=\"true\"> "
          + WebIcons.GRID_VIEW_BTN
          + " </button> <button id=\"listViewBtn\" aria-label=\"List view\" aria-pressed=\"false\">"
          + " "
          + WebIcons.LIST_VIEW_BTN
          + " </button> </div> </div> </header> <div class=\"flex flex-1 overflow-hidden\""
          + " id=\"bodyWrap\"> <aside class=\"sidebar-panel flex h-full w-[240px] shrink-0 flex-col"
          + " border-r border-border bg-sidebar\" id=\"sidebar\" aria-label=\"Drive navigation\">"
          + " <div class=\"flex items-center justify-between px-4 pt-4 pb-2\"> <button class=\"flex"
          + " items-center gap-2 text-sm font-medium text-foreground hover:text-primary\""
          + " id=\"sidebarServerBtn\"> "
          + WebIcons.SIDEBAR_SERVER_BTN
          + " <span>Web Server</span> </button> <button class=\"close-sidebar-btn\""
          + " id=\"closeSidebarBtn\" aria-label=\"Close sidebar\"> "
          + WebIcons.CLOSE_SIDEBAR_BTN
          + " </button> </div> <nav class=\"flex-1 overflow-y-auto sidebar-scroll px-2 py-2\">"
          + " <button class=\"nav-item active\" id=\"sidebarMyDrive\"> "
          + WebIcons.SIDEBAR_MY_DRIVE
          + " <span class=\"truncate\">Web Server</span> </button> <div"
          + " class=\"section-label\">Quick access</div> <button class=\"nav-item\""
          + " id=\"sidebarStarred\"> "
          + WebIcons.SIDEBAR_STARRED
          + " <span class=\"truncate\">Starred</span> </button> </nav> <div"
          + " class=\"sidebar-footer\"> <button class=\"conn-card\" id=\"sidebarConnCard\""
          + " title=\"About this server\"> <span class=\"status-dot\" id=\"connDot\"></span> <span"
          + " class=\"truncate\">Connect at <b id=\"connAddr\">&hellip;</b></span> </button> <div"
          + " id=\"storageWrap\" class=\"storage-wrap\" style=\"display:none;\"> <div class=\"flex"
          + " items-center gap-2 text-xs text-muted-foreground\"> "
          + WebIcons.STORAGE_WRAP
          + " <span>Device storage</span> </div> <div class=\"storage-track mt-1.5\"> <div"
          + " class=\"storage-fill\" id=\"storageFill\" style=\"width: 0%;\"></div> </div> <p"
          + " class=\"mt-1 text-xs text-muted-foreground\" id=\"storageText\">&nbsp;</p> </div>"
          + " </div> </aside> <main class=\"flex flex-1 flex-col overflow-hidden main-content"
          + " min-w-0\" id=\"mainContent\"> <nav class=\"breadcrumb\" aria-label=\"Breadcrumb\""
          + " id=\"breadcrumbNav\"></nav> <div class=\"flex-1 scroll-y-only\" id=\"contentArea\"> ";

  public static void writeHtmlPrologue(PrintWriter out) {
    out.print(FRAG_HEAD);
    out.print(WebUiCss.CSS);
    out.print(FRAG_TOP);
  }

  public static void writeNoScriptFallback(
      PrintWriter out,
      List<StorageItem> items,
      String absoluteBase,
      boolean parentExists,
      String parentAbs) {
    out.print("<noscript><div class=\"list-view\">");
    if (parentExists && parentAbs != null) {
      out.print(
          "<a class=\"item-card noscript-link\" href=\""
              + ServerHandler.escapeHtmlStatic(parentAbs)
              + "\"><div class=\"item-info\"><span>.. Parent directory</span></div></a>");
    }
    for (StorageItem item : items) {
      String encodedName = UrlUtils.encodePathSegment(item.name);
      String itemAbs = (absoluteBase + "/" + encodedName).replaceAll("//+", "/");
      out.print(
          "<a class=\"item-card noscript-link\" href=\""
              + ServerHandler.escapeHtmlStatic(itemAbs)
              + "\">");
      out.print(
          "<div class=\"item-info\"><span>"
              + ServerHandler.escapeHtmlStatic(item.name)
              + (item.isDirectory ? "/" : "")
              + "</span></div>");
      out.print("</a>");
    }
    if (items.isEmpty() && !parentExists) {
      out.print(
          "<div class=\"item-card\"><div class=\"item-info\"><span>This folder is"
              + " empty.</span></div></div>");
    }
    out.print(
        "</div><p class=\"noscript-note\">JavaScript is disabled &ndash; showing a simplified"
            + " read-only listing. Enable JavaScript for uploads, search, previews and folder"
            + " management.</p></noscript>");
  }

  private static final String FRAG_BOTTOM =
      " </div> </main> </div> <div class=\"modal-overlay hidden\" id=\"folderModal\"> <div"
          + " class=\"modal-content\"> <div class=\"flex items-center justify-between mb-4\"> <h3"
          + " class=\"text-lg font-semibold text-foreground\">New Folder</h3> </div> <input"
          + " type=\"text\" placeholder=\"Folder name\" class=\"w-full rounded-lg border"
          + " border-border bg-background px-3 py-2 text-sm text-foreground"
          + " placeholder:text-muted-foreground dialog-form-control\" id=\"folderNameInput\""
          + " value=\"\"> <div class=\"mt-4 flex justify-end gap-2\"> <button class=\"rounded-full"
          + " px-4 py-2 text-sm font-medium text-foreground hover:bg-muted transition-colors\""
          + " id=\"folderModalCancel\">Cancel</button> <button class=\"rounded-full bg-primary px-4"
          + " py-2 text-sm font-medium text-primary-foreground hover:opacity-90 transition-opacity"
          + " disabled:opacity-50\" id=\"folderModalCreate\" disabled=\"disabled\">Create</button>"
          + " </div> </div> </div> <div class=\"modal-overlay hidden\" id=\"textModal\"> <div"
          + " class=\"modal-content max-w-md\"> <div class=\"flex items-center justify-between"
          + " mb-4\"> <h3 class=\"text-lg font-semibold text-foreground\">New Text File</h3> </div>"
          + " <div class=\"space-y-3\"> <div> <label class=\"block text-xs font-medium"
          + " text-muted-foreground mb-1\">File name</label> <input type=\"text\""
          + " placeholder=\"untitled.txt\" class=\"w-full rounded-lg border border-border"
          + " bg-background px-3 py-2 text-sm text-foreground placeholder:text-muted-foreground"
          + " dialog-form-control\" id=\"textFileName\" value=\"\"> </div> <div> <label"
          + " class=\"block text-xs font-medium text-muted-foreground mb-1\">Content</label>"
          + " <textarea placeholder=\"Write your text here...\" rows=\"6\" class=\"w-full"
          + " rounded-lg border border-border bg-background px-3 py-2 text-sm text-foreground"
          + " placeholder:text-muted-foreground dialog-form-control dialog-form-textarea\""
          + " id=\"textContent\"></textarea> </div> </div> <div class=\"mt-4 flex justify-end"
          + " gap-2\"> <button class=\"rounded-full px-4 py-2 text-sm font-medium text-foreground"
          + " hover:bg-muted transition-colors\" id=\"textModalCancel\">Cancel</button> <button"
          + " class=\"rounded-full bg-primary px-4 py-2 text-sm font-medium text-primary-foreground"
          + " hover:opacity-90 transition-opacity disabled:opacity-50\" id=\"textModalCreate\""
          + " disabled=\"disabled\">Create</button> </div> </div> </div> <div class=\"modal-overlay"
          + " hidden\" id=\"editModal\"> <div class=\"modal-content max-w-md\"> <div class=\"flex"
          + " items-center justify-between mb-4\"> <h3 class=\"text-lg font-semibold"
          + " text-foreground\" id=\"editModalTitle\">Edit File</h3> </div> <div"
          + " class=\"space-y-3\"> <div> <label class=\"block text-xs font-medium"
          + " text-muted-foreground mb-1\">File name</label> <input type=\"text\" class=\"w-full"
          + " rounded-lg border border-border bg-background px-3 py-2 text-sm text-foreground"
          + " placeholder:text-muted-foreground dialog-form-control\" id=\"editFileName\""
          + " value=\"\"> </div> <div> <label class=\"block text-xs font-medium"
          + " text-muted-foreground mb-1\">Content</label> <textarea rows=\"8\" class=\"w-full"
          + " rounded-lg border border-border bg-background px-3 py-2 text-sm text-foreground"
          + " placeholder:text-muted-foreground dialog-form-control dialog-form-textarea\""
          + " id=\"editFileContent\"></textarea> </div> </div> <div class=\"mt-4 flex justify-end"
          + " gap-2\"> <button class=\"rounded-full px-4 py-2 text-sm font-medium text-foreground"
          + " hover:bg-muted transition-colors\" id=\"editModalCancel\">Cancel</button> <button"
          + " class=\"rounded-full bg-primary px-4 py-2 text-sm font-medium text-primary-foreground"
          + " hover:opacity-90 transition-opacity\" id=\"editModalSave\">Save</button> </div>"
          + " </div> </div> <div class=\"modal-overlay hidden\" id=\"renameModal\"> <div"
          + " class=\"modal-content\"> <div class=\"flex items-center justify-between mb-4\"> <h3"
          + " class=\"text-lg font-semibold text-foreground\">Rename</h3> </div> <input"
          + " type=\"text\" class=\"w-full rounded-lg border border-border bg-background px-3 py-2"
          + " text-sm text-foreground dialog-form-control\" id=\"renameInput\" value=\"\"> <div"
          + " class=\"mt-4 flex justify-end gap-2\"> <button class=\"rounded-full px-4 py-2 text-sm"
          + " font-medium text-foreground hover:bg-muted transition-colors\""
          + " id=\"renameModalCancel\">Cancel</button> <button class=\"rounded-full bg-primary px-4"
          + " py-2 text-sm font-medium text-primary-foreground hover:opacity-90"
          + " transition-opacity\" id=\"renameModalSave\">Save</button> </div> </div> </div> <div"
          + " class=\"modal-overlay hidden\" id=\"deleteModal\"> <div class=\"modal-content\"> <h3"
          + " class=\"text-lg font-semibold text-foreground\" id=\"deleteModalTitle\">Delete this"
          + " item?</h3> <p class=\"mt-1 text-sm text-muted-foreground\" id=\"deleteModalSub\">This"
          + " can't be undone once removed from the device.</p> <div class=\"mt-4 flex justify-end"
          + " gap-2\"> <button class=\"rounded-full px-4 py-2 text-sm font-medium text-foreground"
          + " transition-colors\" id=\"deleteModalCancel\">Cancel</button> <button"
          + " class=\"rounded-full px-4 py-2 text-sm font-medium transition-opacity"
          + " hover:opacity-90 confirm-delete-btn\" id=\"deleteModalConfirm\">Delete</button>"
          + " </div> </div> </div> <div class=\"modal-overlay hidden\" id=\"authModal\"> <div"
          + " class=\"modal-content auth-modal-content\"> <div class=\"auth-modal-heading\"> <h3"
          + " class=\"text-lg font-semibold text-foreground\" id=\"authModalTitle\">Unlock Secure"
          + " Mode</h3> <p class=\"auth-modal-subtitle\" id=\"authModalSubtitle\">Owner"
          + " authentication protects file changes.</p> </div> <div id=\"authModalBody\""
          + " class=\"mt-2 text-sm text-muted-foreground\">Sign in once with the owner account to"
          + " unlock protected file changes for this browser session.</div> <div"
          + " id=\"authTransportWarning\" class=\"auth-transport-warning\""
          + " style=\"display:none;\"></div> <div class=\"auth-session-status\""
          + " id=\"authSessionStatus\" style=\"display:none;\"><span"
          + " class=\"auth-session-dot\"></span><span class=\"secure-session-pill\""
          + " id=\"authSessionPill\">Unlocked</span><span class=\"auth-session-meta\""
          + " id=\"authSessionMeta\">This browser session is active.</span></div> <div"
          + " id=\"authLoginFields\" class=\"mt-4 space-y-3\"> <label"
          + " class=\"auth-field\"><span>Username</span><input id=\"authUsername\" type=\"text\""
          + " autocomplete=\"username\" autocapitalize=\"none\" autocorrect=\"off\""
          + " spellcheck=\"false\" maxlength=\"64\" placeholder=\"Username\"></label> <label"
          + " class=\"auth-field\"><span>Password</span><input id=\"authPassword\""
          + " type=\"password\" autocomplete=\"current-password\" autocapitalize=\"none\""
          + " autocorrect=\"off\" spellcheck=\"false\" maxlength=\"128\""
          + " placeholder=\"Password\"></label> </div> <p id=\"authModalError\""
          + " class=\"auth-error\" role=\"alert\" style=\"display:none;\"></p> <div"
          + " class=\"auth-modal-actions mt-5\"> <button class=\"rounded-full px-4 py-2 text-sm"
          + " font-medium text-foreground hover:bg-muted transition-colors\""
          + " id=\"authModalClose2\">Cancel</button> <button class=\"rounded-full px-4 py-2 text-sm"
          + " font-medium text-foreground hover:bg-muted transition-colors\" id=\"authModalLock\""
          + " style=\"display:none;\">Lock now</button> <button class=\"rounded-full bg-primary"
          + " px-4 py-2 text-sm font-medium text-primary-foreground hover:opacity-90"
          + " transition-opacity\" id=\"authModalUnlock\">Unlock</button> </div> </div> </div> <div"
          + " class=\"modal-overlay preview-overlay hidden\" id=\"previewModal\"> <div"
          + " class=\"modal-content\"> <div class=\"preview-head\"> <span class=\"preview-name\""
          + " id=\"previewName\">file</span> <a id=\"previewOpenTab\" target=\"_blank\""
          + " rel=\"noopener\" title=\"Open in new tab\"> "
          + WebIcons.PREVIEW_OPEN_TAB
          + " </a> <a id=\"previewDownload\" download title=\"Download\"> "
          + WebIcons.PREVIEW_DOWNLOAD
          + " </a> <button id=\"previewEditToggle\" title=\"Edit\" style=\"display:none;\"> "
          + WebIcons.PREVIEW_EDIT_TOGGLE
          + " </button> <button id=\"previewClose\" aria-label=\"Close\"> "
          + WebIcons.PREVIEW_CLOSE
          + " </button> </div> <div class=\"preview-body\" id=\"previewBody\"></div> <div"
          + " class=\"preview-foot\" id=\"previewFoot\" style=\"display:none;\"> <button"
          + " class=\"rounded-full px-4 py-2 text-sm font-medium text-foreground hover:bg-muted"
          + " transition-colors\" id=\"previewEditCancel\">Cancel</button> <button"
          + " class=\"rounded-full bg-primary px-4 py-2 text-sm font-medium text-primary-foreground"
          + " hover:opacity-90 transition-opacity\" id=\"previewEditSave\">Save</button> </div>"
          + " </div> </div> <input type=\"file\" id=\"fileInput\" multiple=\"multiple\""
          + " class=\"hidden\" disabled=\"disabled\" aria-hidden=\"true\" tabindex=\"-1\"> <div"
          + " class=\"upload-panel\" id=\"uploadPanel\" aria-hidden=\"true\"> <div"
          + " class=\"upload-head\"> "
          + WebIcons.UPLOAD_PANEL_ICON
          + " <span id=\"uploadPanelTitle\">Uploading</span> <button id=\"uploadPanelClose\""
          + " aria-label=\"Close\"> "
          + WebIcons.UPLOAD_PANEL_CLOSE
          + " </button> </div> <div class=\"upload-list\" id=\"uploadList\"></div> </div> <div"
          + " class=\"toasts\" id=\"toasts\"></div> </div> </div> ";

  public static void writeJavaScript(
      PrintWriter out,
      String absoluteBase,
      boolean hostHtmlEnabled,
      boolean authRequired,
      boolean authenticated,
      long authExpiresInSeconds,
      String itemsJson,
      boolean parentExists,
      boolean truncated,
      int total,
      int offset,
      int limit,
      long freeSpace,
      long totalSpace) {
    out.print(FRAG_BOTTOM);
    out.print("<script>\n");
    out.print("var hostHtmlEnabled = " + hostHtmlEnabled + ";\n");
    out.print("var serverBase = '" + ServerHandler.escapeJsStatic(absoluteBase) + "';\n");
    out.print("if(!serverBase.endsWith('/')) serverBase += '/';\n");
    out.print("var currentFolder = serverBase;\n");
    out.print("var initialAuthenticated = " + authenticated + ";\n");
    out.print("var initialAuthRequired = " + authRequired + ";\n");
    out.print("var initialAuthExpiresInSeconds = " + Math.max(0L, authExpiresInSeconds) + ";\n");
    out.print("var initialParentExists = " + parentExists + ";\n");
    out.print("var initialTruncated = " + truncated + ";\n");
    out.print("var initialTotal = " + total + ";\n");
    out.print("var initialOffset = " + offset + ";\n");
    out.print("var initialLimit = " + limit + ";\n");
    out.print("var initialFreeSpace = " + freeSpace + ";\n");
    out.print("var initialTotalSpace = " + totalSpace + ";\n");
    String safeItemsJson = (itemsJson != null ? itemsJson : "[]").replace("</", "<\\/");
    out.print("var initialItems = " + safeItemsJson + ";\n");
    out.print(WebUiJs.JS_FUNCTIONS);
    out.print("</script>\n");
    out.print("</body>\n</html>");
  }

  public static void write404ErrorPage(OutputStream rawOut) {
    try {
      String html =
          "<!DOCTYPE html>\n"
              + "<html><head>\n"
              + "<meta charset=\"UTF-8\">\n"
              + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
              + "<meta name=\"theme-color\" content=\"#121212\">\n"
              + "<script>(function(){var"
              + " t='';try{t=window.localStorage.getItem('ws_theme')||'';}catch(e){}if(t!=='dark'&&t!=='light')t=(window.matchMedia&&matchMedia('(prefers-color-scheme:"
              + " dark)').matches)?'dark':'light';if(t==='dark'){document.documentElement.classList.add('dark');document.documentElement.style.colorScheme='dark';}else{document.documentElement.style.colorScheme='light';}var"
              + " m=document.querySelector('meta[name=\"theme-color\"]');if(m)m.setAttribute('content',t==='dark'?'#121212':'#f8fafd');})();</script>\n"
              + "<title>404 Not Found</title>\n"
              + "<link rel=\"icon\" type=\"image/png\" href=\"/favicon.ico\">\n"
              + "<style>"
              + WebUiCss.ERROR_404_CSS
              + "</style>\n"
              + "</head><body>\n"
              + "<div class=\"error-card\">\n"
              + "  <h1>404</h1>\n"
              + "  <div class=\"not-found-text\">Not Found</div>\n"
              + "  <a href=\"/\" class=\"home-link\">Back to home</a>\n"
              + "</div>\n"
              + "</body></html>";
      byte[] content = html.getBytes(StandardCharsets.UTF_8);
      String hdr =
          "HTTP/1.1 404 NOT FOUND\r\n"
              + "Server: WebServer/4.0\r\n"
              + "Content-Length: "
              + content.length
              + "\r\n"
              + "Connection: close\r\n"
              + "Content-Type: text/html; charset=UTF-8\r\n\r\n";
      rawOut.write(hdr.getBytes(StandardCharsets.ISO_8859_1));
      rawOut.write(content);
      rawOut.flush();
    } catch (Exception ignored) {
    }
  }
}
