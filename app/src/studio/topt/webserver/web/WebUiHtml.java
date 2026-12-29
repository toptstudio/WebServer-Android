package studio.topt.webserver.web;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import studio.topt.webserver.server.ServerHandler;
import studio.topt.webserver.storage.StorageItem;
import studio.topt.webserver.util.UrlUtils;

public class WebUiHtml {
  private static final String FRAG_HEAD =
      "<!DOCTYPE html>\n"
          + "<html lang=\"en\">\n"
          + "<head>\n"
          + "<meta charset=\"UTF-8\">\n"
          + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1,"
          + " viewport-fit=cover\">\n"
          + "<meta http-equiv=\"Cache-Control\" content=\"no-store, no-cache, must-revalidate\">\n"
          + "<meta http-equiv=\"Pragma\" content=\"no-cache\">\n"
          + "<meta http-equiv=\"Expires\" content=\"0\">\n"
          + "<meta name=\"theme-color\" content=\"#121212\">\n"
          + "<script>\n"
          + "(function(){\n"
          + "var t='';\n"
          + "try{t=window.localStorage.getItem('ws_theme')||'';}catch(storageError){}\n"
          + "if(t!=='dark'&&t!=='light')t=(window.matchMedia&&window.matchMedia('(prefers-color-scheme:"
          + " dark)').matches)?'dark':'light';\n"
          + "if(t==='dark'){document.documentElement.classList.add('dark');document.documentElement.style.colorScheme='dark';}\n"
          + "else{document.documentElement.style.colorScheme='light';}\n"
          + "var m=document.querySelector('meta[name=\"theme-color\"]');\n"
          + "if(m)m.setAttribute('content',t==='dark'?'#121212':'#f8fafd');\n"
          + "})();\n"
          + "</script>\n"
          + "<title>Web Server</title>\n"
          + "<link rel=\"icon\" type=\"image/png\" href=\"/favicon.ico\">\n"
          + "<style>\n";
  private static final String FRAG_TOP =
      "</style>\n"
          + "</head>\n"
          + "<body>\n"
          + "\n"
          + "<div id=\"root\">\n"
          + "    <div class=\"flex h-screen flex-col overflow-hidden bg-background\" id=\"app\">\n"
          + "\n"
          + "        <div class=\"panel-overlay\" id=\"panelOverlay\"></div>\n"
          + "\n"
          + "        <div class=\"details-panel\" id=\"detailsPanel\">\n"
          + "            <div class=\"panel-header\">\n"
          + "                <h3 id=\"panelTitle\">Details</h3>\n"
          + "                <button id=\"panelCloseBtn\" aria-label=\"Close details\">\n"
          + "                    "
          + WebIcons.PANEL_CLOSE_BTN
          + "\n"
          + "                </button>\n"
          + "            </div>\n"
          + "            <div class=\"panel-body\" id=\"panelBody\"></div>\n"
          + "            <div class=\"panel-actions\" id=\"panelActions\"></div>\n"
          + "        </div>\n"
          + "\n"
          + "        <div class=\"sidebar-overlay\" id=\"sidebarOverlay\"></div>\n"
          + "\n"
          + "        <header class=\"header-wrap\" id=\"mainHeader\">\n"
          + "            <button class=\"menu-toggle\" id=\"menuToggle\" type=\"button\""
          + " aria-label=\"Open navigation menu\" title=\"Open navigation menu\">\n"
          + "                "
          + WebIcons.MENU_TOGGLE
          + "\n"
          + "            </button>\n"
          + "\n"
          + "            <div class=\"relative new-action-wrap\" style=\"display:none;\""
          + " aria-hidden=\"true\" inert>\n"
          + "                <button class=\"new-btn\" id=\"newBtn\" type=\"button\""
          + " style=\"display:none;\" disabled aria-label=\"Create or upload files\" title=\"Create"
          + " or upload files\" aria-haspopup=\"menu\" aria-expanded=\"false\">\n"
          + "                    "
          + WebIcons.NEW_BTN
          + "\n"
          + "                </button>\n"
          + "                <div class=\"dropdown-menu hidden\" id=\"newDropdown\" role=\"menu\""
          + " aria-hidden=\"true\">\n"
          + "                    <button class=\"dropdown-item\" data-action=\"folder\">\n"
          + "                        "
          + WebIcons.ACTION_FOLDER
          + "\n"
          + "                        <span>New Folder</span>\n"
          + "                    </button>\n"
          + "                    <button class=\"dropdown-item\" data-action=\"text\">\n"
          + "                        "
          + WebIcons.ACTION_TEXT
          + "\n"
          + "                        <span>New Text File</span>\n"
          + "                    </button>\n"
          + "                    <button class=\"dropdown-item\" data-action=\"upload\">\n"
          + "                        "
          + WebIcons.ACTION_UPLOAD
          + "\n"
          + "                        <span>Upload File</span>\n"
          + "                    </button>\n"
          + "                    <div class=\"dropdown-divider\"></div>\n"
          + "                    <button class=\"dropdown-item\" data-action=\"chunked\">\n"
          + "                        "
          + WebIcons.ACTION_CHUNKED
          + "\n"
          + "                        <span>Chunked Upload</span>\n"
          + "                    </button>\n"
          + "                </div>\n"
          + "            </div>\n"
          + "\n"
          + "            <div class=\"search-wrap\">\n"
          + "                "
          + WebIcons.SEARCH_ICON
          + "\n"
          + "                <input type=\"text\" placeholder=\"Search in Server\""
          + " aria-label=\"Search in Server\" id=\"searchInput\">\n"
          + "            </div>\n"
          + "\n"
          + "            <div class=\"header-controls\">\n"
          + "                <button class=\"unlock-btn\" id=\"unlockBtn\" type=\"button\""
          + " style=\"display:none;\" aria-label=\"Unlock Secure Mode\">\n"
          + "                    <svg viewBox=\"0 0 24 24\" width=\"16\" height=\"16\""
          + " fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\""
          + " stroke-linejoin=\"round\"><rect x=\"3\" y=\"10\" width=\"18\" height=\"11\""
          + " rx=\"2\"/><path d=\"M7 10V7a5 5 0 0 1 10 0\"/></svg>\n"
          + "                    <span id=\"unlockBtnLabel\">Unlock</span>\n"
          + "                </button>\n"
          + "                <button class=\"theme-toggle\" id=\"themeToggle\" aria-label=\"Toggle"
          + " theme\">\n"
          + "                    "
          + WebIcons.THEME_TOGGLE
          + "\n"
          + "                </button>\n"
          + "                <button class=\"sort-order-btn\" id=\"sortOrderBtn\" aria-label=\"Sort"
          + " order\" title=\"Sorted by name (asc)\">\n"
          + "                    "
          + WebIcons.SORT_ORDER_BTN
          + "\n"
          + "                </button>\n"
          + "                <div class=\"view-toggle ml-2\">\n"
          + "                    <button class=\"active\" id=\"gridViewBtn\" aria-label=\"Grid"
          + " view\" aria-pressed=\"true\">\n"
          + "                        "
          + WebIcons.GRID_VIEW_BTN
          + "\n"
          + "                    </button>\n"
          + "                    <button id=\"listViewBtn\" aria-label=\"List view\""
          + " aria-pressed=\"false\">\n"
          + "                        "
          + WebIcons.LIST_VIEW_BTN
          + "\n"
          + "                    </button>\n"
          + "                </div>\n"
          + "            </div>\n"
          + "        </header>\n"
          + "\n"
          + "        <div class=\"flex flex-1 overflow-hidden\" id=\"bodyWrap\">\n"
          + "\n"
          + "            <aside class=\"sidebar-panel flex h-full w-[240px] shrink-0 flex-col"
          + " border-r border-border bg-sidebar\" id=\"sidebar\" aria-label=\"Drive navigation\">\n"
          + "                <div class=\"flex items-center justify-between px-4 pt-4 pb-2\">\n"
          + "                    <button class=\"flex items-center gap-2 text-sm font-medium"
          + " text-foreground hover:text-primary\" id=\"sidebarServerBtn\">\n"
          + "                        "
          + WebIcons.SIDEBAR_SERVER_BTN
          + "\n"
          + "                        <span>Web Server</span>\n"
          + "                    </button>\n"
          + "                    <button class=\"close-sidebar-btn\" id=\"closeSidebarBtn\""
          + " aria-label=\"Close sidebar\">\n"
          + "                        "
          + WebIcons.CLOSE_SIDEBAR_BTN
          + "\n"
          + "                    </button>\n"
          + "                </div>\n"
          + "\n"
          + "                <nav class=\"flex-1 overflow-y-auto sidebar-scroll px-2 py-2\">\n"
          + "                    <button class=\"nav-item active\" id=\"sidebarMyDrive\">\n"
          + "                        "
          + WebIcons.SIDEBAR_MY_DRIVE
          + "\n"
          + "                        <span class=\"truncate\">Web Server</span>\n"
          + "                    </button>\n"
          + "\n"
          + "                    <div class=\"section-label\">Quick access</div>\n"
          + "\n"
          + "                    <button class=\"nav-item\" id=\"sidebarStarred\">\n"
          + "                        "
          + WebIcons.SIDEBAR_STARRED
          + "\n"
          + "                        <span class=\"truncate\">Starred</span>\n"
          + "                    </button>\n"
          + "                </nav>\n"
          + "\n"
          + "                <div class=\"sidebar-footer\">\n"
          + "                    <button class=\"conn-card\" id=\"sidebarConnCard\" title=\"About"
          + " this server\">\n"
          + "                        <span class=\"status-dot\" id=\"connDot\"></span>\n"
          + "                        <span class=\"truncate\">Connect at <b"
          + " id=\"connAddr\">&hellip;</b></span>\n"
          + "                    </button>\n"
          + "                    <div id=\"storageWrap\" class=\"storage-wrap\""
          + " style=\"display:none;\">\n"
          + "                        <div class=\"flex items-center gap-2 text-xs"
          + " text-muted-foreground\">\n"
          + "                            "
          + WebIcons.STORAGE_WRAP
          + "\n"
          + "                            <span>Device storage</span>\n"
          + "                        </div>\n"
          + "                        <div class=\"storage-track mt-1.5\">\n"
          + "                            <div class=\"storage-fill\" id=\"storageFill\""
          + " style=\"width: 0%;\"></div>\n"
          + "                        </div>\n"
          + "                        <p class=\"mt-1 text-xs text-muted-foreground\""
          + " id=\"storageText\">&nbsp;</p>\n"
          + "                    </div>\n"
          + "                </div>\n"
          + "            </aside>\n"
          + "\n"
          + "            <main class=\"flex flex-1 flex-col overflow-hidden main-content min-w-0\""
          + " id=\"mainContent\">\n"
          + "                <nav class=\"breadcrumb\" aria-label=\"Breadcrumb\""
          + " id=\"breadcrumbNav\"></nav>\n"
          + "                <div class=\"flex-1 scroll-y-only\" id=\"contentArea\">\n";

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
      "                </div>\n"
          + "            </main>\n"
          + "        </div>\n"
          + "\n"
          + "        <div class=\"modal-overlay hidden\" id=\"folderModal\">\n"
          + "            <div class=\"modal-content\">\n"
          + "                <div class=\"flex items-center justify-between mb-4\">\n"
          + "                    <h3 class=\"text-lg font-semibold text-foreground\">New"
          + " Folder</h3>\n"
          + "                </div>\n"
          + "                <input type=\"text\" placeholder=\"Folder name\" class=\"w-full"
          + " rounded-lg border border-border bg-background px-3 py-2 text-sm text-foreground"
          + " placeholder:text-muted-foreground dialog-form-control\" id=\"folderNameInput\""
          + " value=\"\">\n"
          + "                <div class=\"mt-4 flex justify-end gap-2\">\n"
          + "                    <button class=\"rounded-full px-4 py-2 text-sm font-medium"
          + " text-foreground hover:bg-muted transition-colors\""
          + " id=\"folderModalCancel\">Cancel</button>\n"
          + "                    <button class=\"rounded-full bg-primary px-4 py-2 text-sm"
          + " font-medium text-primary-foreground hover:opacity-90 transition-opacity"
          + " disabled:opacity-50\" id=\"folderModalCreate\" disabled>Create</button>\n"
          + "                </div>\n"
          + "            </div>\n"
          + "        </div>\n"
          + "\n"
          + "        <div class=\"modal-overlay hidden\" id=\"textModal\">\n"
          + "            <div class=\"modal-content max-w-md\">\n"
          + "                <div class=\"flex items-center justify-between mb-4\">\n"
          + "                    <h3 class=\"text-lg font-semibold text-foreground\">New Text"
          + " File</h3>\n"
          + "                </div>\n"
          + "                <div class=\"space-y-3\">\n"
          + "                    <div>\n"
          + "                        <label class=\"block text-xs font-medium text-muted-foreground"
          + " mb-1\">File name</label>\n"
          + "                        <input type=\"text\" placeholder=\"untitled.txt\""
          + " class=\"w-full rounded-lg border border-border bg-background px-3 py-2 text-sm"
          + " text-foreground placeholder:text-muted-foreground dialog-form-control\""
          + " id=\"textFileName\" value=\"\">\n"
          + "                    </div>\n"
          + "                    <div>\n"
          + "                        <label class=\"block text-xs font-medium text-muted-foreground"
          + " mb-1\">Content</label>\n"
          + "                        <textarea placeholder=\"Write your text here...\" rows=\"6\""
          + " class=\"w-full rounded-lg border border-border bg-background px-3 py-2 text-sm"
          + " text-foreground placeholder:text-muted-foreground dialog-form-control"
          + " dialog-form-textarea\" id=\"textContent\"></textarea>\n"
          + "                    </div>\n"
          + "                </div>\n"
          + "                <div class=\"mt-4 flex justify-end gap-2\">\n"
          + "                    <button class=\"rounded-full px-4 py-2 text-sm font-medium"
          + " text-foreground hover:bg-muted transition-colors\""
          + " id=\"textModalCancel\">Cancel</button>\n"
          + "                    <button class=\"rounded-full bg-primary px-4 py-2 text-sm"
          + " font-medium text-primary-foreground hover:opacity-90 transition-opacity"
          + " disabled:opacity-50\" id=\"textModalCreate\" disabled>Create</button>\n"
          + "                </div>\n"
          + "            </div>\n"
          + "        </div>\n"
          + "\n"
          + "        <div class=\"modal-overlay hidden\" id=\"editModal\">\n"
          + "            <div class=\"modal-content max-w-md\">\n"
          + "                <div class=\"flex items-center justify-between mb-4\">\n"
          + "                    <h3 class=\"text-lg font-semibold text-foreground\""
          + " id=\"editModalTitle\">Edit File</h3>\n"
          + "                </div>\n"
          + "                <div class=\"space-y-3\">\n"
          + "                    <div>\n"
          + "                        <label class=\"block text-xs font-medium text-muted-foreground"
          + " mb-1\">File name</label>\n"
          + "                        <input type=\"text\" class=\"w-full rounded-lg border"
          + " border-border bg-background px-3 py-2 text-sm text-foreground"
          + " placeholder:text-muted-foreground dialog-form-control\" id=\"editFileName\""
          + " value=\"\">\n"
          + "                    </div>\n"
          + "                    <div>\n"
          + "                        <label class=\"block text-xs font-medium text-muted-foreground"
          + " mb-1\">Content</label>\n"
          + "                        <textarea rows=\"8\" class=\"w-full rounded-lg border"
          + " border-border bg-background px-3 py-2 text-sm text-foreground"
          + " placeholder:text-muted-foreground dialog-form-control dialog-form-textarea\""
          + " id=\"editFileContent\"></textarea>\n"
          + "                    </div>\n"
          + "                </div>\n"
          + "                <div class=\"mt-4 flex justify-end gap-2\">\n"
          + "                    <button class=\"rounded-full px-4 py-2 text-sm font-medium"
          + " text-foreground hover:bg-muted transition-colors\""
          + " id=\"editModalCancel\">Cancel</button>\n"
          + "                    <button class=\"rounded-full bg-primary px-4 py-2 text-sm"
          + " font-medium text-primary-foreground hover:opacity-90 transition-opacity\""
          + " id=\"editModalSave\">Save</button>\n"
          + "                </div>\n"
          + "            </div>\n"
          + "        </div>\n"
          + "\n"
          + "        <div class=\"modal-overlay hidden\" id=\"renameModal\">\n"
          + "            <div class=\"modal-content\">\n"
          + "                <div class=\"flex items-center justify-between mb-4\">\n"
          + "                    <h3 class=\"text-lg font-semibold text-foreground\">Rename</h3>\n"
          + "                </div>\n"
          + "                <input type=\"text\" class=\"w-full rounded-lg border border-border"
          + " bg-background px-3 py-2 text-sm text-foreground dialog-form-control\""
          + " id=\"renameInput\" value=\"\">\n"
          + "                <div class=\"mt-4 flex justify-end gap-2\">\n"
          + "                    <button class=\"rounded-full px-4 py-2 text-sm font-medium"
          + " text-foreground hover:bg-muted transition-colors\""
          + " id=\"renameModalCancel\">Cancel</button>\n"
          + "                    <button class=\"rounded-full bg-primary px-4 py-2 text-sm"
          + " font-medium text-primary-foreground hover:opacity-90 transition-opacity\""
          + " id=\"renameModalSave\">Save</button>\n"
          + "                </div>\n"
          + "            </div>\n"
          + "        </div>\n"
          + "\n"
          + "        <div class=\"modal-overlay hidden\" id=\"deleteModal\">\n"
          + "            <div class=\"modal-content\">\n"
          + "                <h3 class=\"text-lg font-semibold text-foreground\""
          + " id=\"deleteModalTitle\">Delete this item?</h3>\n"
          + "                <p class=\"mt-1 text-sm text-muted-foreground\""
          + " id=\"deleteModalSub\">This can't be undone once removed from the device.</p>\n"
          + "                <div class=\"mt-4 flex justify-end gap-2\">\n"
          + "                    <button class=\"rounded-full px-4 py-2 text-sm font-medium"
          + " text-foreground transition-colors\" id=\"deleteModalCancel\">Cancel</button>\n"
          + "                    <button class=\"rounded-full px-4 py-2 text-sm font-medium"
          + " transition-opacity hover:opacity-90 confirm-delete-btn\""
          + " id=\"deleteModalConfirm\">Delete</button>\n"
          + "                </div>\n"
          + "            </div>\n"
          + "        </div>\n"
          + "\n"
          + "        <div class=\"modal-overlay hidden\" id=\"authModal\">\n"
          + "            <div class=\"modal-content auth-modal-content\">\n"
          + "                <div class=\"auth-modal-heading\">\n"
          + "                    <h3 class=\"text-lg font-semibold text-foreground\""
          + " id=\"authModalTitle\">Unlock Secure Mode</h3>\n"
          + "                    <p class=\"auth-modal-subtitle\" id=\"authModalSubtitle\">Owner"
          + " authentication protects file changes.</p>\n"
          + "                </div>\n"
          + "                <div id=\"authModalBody\" class=\"mt-2 text-sm"
          + " text-muted-foreground\">Sign in once with the owner account to unlock protected file"
          + " changes for this browser session.</div>\n"
          + "                <div id=\"authTransportWarning\" class=\"auth-transport-warning\""
          + " style=\"display:none;\"></div>\n"
          + "                <div class=\"auth-session-status\" id=\"authSessionStatus\""
          + " style=\"display:none;\"><span class=\"auth-session-dot\"></span><span"
          + " class=\"secure-session-pill\" id=\"authSessionPill\">Unlocked</span><span"
          + " class=\"auth-session-meta\" id=\"authSessionMeta\">This browser session is"
          + " active.</span></div>\n"
          + "                <div id=\"authLoginFields\" class=\"mt-4 space-y-3\">\n"
          + "                    <label class=\"auth-field\"><span>Username</span><input"
          + " id=\"authUsername\" type=\"text\" autocomplete=\"username\" autocapitalize=\"none\""
          + " autocorrect=\"off\" spellcheck=\"false\" maxlength=\"64\""
          + " placeholder=\"Username\"></label>\n"
          + "                    <label class=\"auth-field\"><span>Password</span><input"
          + " id=\"authPassword\" type=\"password\" autocomplete=\"current-password\""
          + " autocapitalize=\"none\" autocorrect=\"off\" spellcheck=\"false\" maxlength=\"128\""
          + " placeholder=\"Password\"></label>\n"
          + "                </div>\n"
          + "                <p id=\"authModalError\" class=\"auth-error\" role=\"alert\""
          + " style=\"display:none;\"></p>\n"
          + "                <div class=\"auth-modal-actions mt-5\">\n"
          + "                    <button class=\"rounded-full px-4 py-2 text-sm font-medium"
          + " text-foreground hover:bg-muted transition-colors\""
          + " id=\"authModalClose2\">Cancel</button>\n"
          + "                    <button class=\"rounded-full px-4 py-2 text-sm font-medium"
          + " text-foreground hover:bg-muted transition-colors\" id=\"authModalLock\""
          + " style=\"display:none;\">Lock now</button>\n"
          + "                    <button class=\"rounded-full bg-primary px-4 py-2 text-sm"
          + " font-medium text-primary-foreground hover:opacity-90 transition-opacity\""
          + " id=\"authModalUnlock\">Unlock</button>\n"
          + "                </div>\n"
          + "            </div>\n"
          + "        </div>\n"
          + "\n"
          + "        <div class=\"modal-overlay preview-overlay hidden\" id=\"previewModal\">\n"
          + "            <div class=\"modal-content\">\n"
          + "                <div class=\"preview-head\">\n"
          + "                    <span class=\"preview-name\" id=\"previewName\">file</span>\n"
          + "                    <a id=\"previewOpenTab\" target=\"_blank\" rel=\"noopener\""
          + " title=\"Open in new tab\">\n"
          + "                        "
          + WebIcons.PREVIEW_OPEN_TAB
          + "\n"
          + "                    </a>\n"
          + "                    <a id=\"previewDownload\" download title=\"Download\">\n"
          + "                        "
          + WebIcons.PREVIEW_DOWNLOAD
          + "\n"
          + "                    </a>\n"
          + "                    <button id=\"previewEditToggle\" title=\"Edit\""
          + " style=\"display:none;\">\n"
          + "                        "
          + WebIcons.PREVIEW_EDIT_TOGGLE
          + "\n"
          + "                    </button>\n"
          + "                    <button id=\"previewClose\" aria-label=\"Close\">\n"
          + "                        "
          + WebIcons.PREVIEW_CLOSE
          + "\n"
          + "                    </button>\n"
          + "                </div>\n"
          + "                <div class=\"preview-body\" id=\"previewBody\"></div>\n"
          + "                <div class=\"preview-foot\" id=\"previewFoot\""
          + " style=\"display:none;\">\n"
          + "                    <button class=\"rounded-full px-4 py-2 text-sm font-medium"
          + " text-foreground hover:bg-muted transition-colors\""
          + " id=\"previewEditCancel\">Cancel</button>\n"
          + "                    <button class=\"rounded-full bg-primary px-4 py-2 text-sm"
          + " font-medium text-primary-foreground hover:opacity-90 transition-opacity\""
          + " id=\"previewEditSave\">Save</button>\n"
          + "                </div>\n"
          + "            </div>\n"
          + "        </div>\n"
          + "\n"
          + "        <input type=\"file\" id=\"fileInput\" multiple class=\"hidden\" disabled"
          + " aria-hidden=\"true\" tabindex=\"-1\">\n"
          + "\n"
          + "        <div class=\"upload-panel\" id=\"uploadPanel\" aria-hidden=\"true\">\n"
          + "            <div class=\"upload-head\">\n"
          + "                "
          + WebIcons.UPLOAD_PANEL_ICON
          + "\n"
          + "                <span id=\"uploadPanelTitle\">Uploading</span>\n"
          + "                <button id=\"uploadPanelClose\" aria-label=\"Close\">\n"
          + "                    "
          + WebIcons.UPLOAD_PANEL_CLOSE
          + "\n"
          + "                </button>\n"
          + "            </div>\n"
          + "            <div class=\"upload-list\" id=\"uploadList\"></div>\n"
          + "        </div>\n"
          + "\n"
          + "        <div class=\"toasts\" id=\"toasts\"></div>\n"
          + "\n"
          + "    </div>\n"
          + "</div>\n"
          + "\n"
          + "\n";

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
