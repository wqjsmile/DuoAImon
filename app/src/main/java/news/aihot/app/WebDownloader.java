package news.aihot.app;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Looper;
import android.text.TextUtils;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import java.io.File;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.Locale;

/**
 * 通过系统 {@link DownloadManager} 下载 WebView 中的文件，全程不需要运行时权限。
 *
 * <p>API 29+ 写入公共“下载”目录；API 26–28 写入应用专属外部下载目录
 * （{@code getExternalFilesDir(DIRECTORY_DOWNLOADS)}），无需存储权限。</p>
 */
public final class WebDownloader {

    private static final int MAX_FILE_NAME_LENGTH = 120;
    private static final String FALLBACK_NAME = "download";
    private static final String FALLBACK_EXTENSION = "bin";

    private WebDownloader() {
        // 工具类，禁止实例化。
    }

    /**
     * 开始下载。
     *
     * @param contentLength 服务端给出的长度，仅作调用契约保留
     */
    public static void start(final Activity activity, final String url, final String userAgent,
                             final String contentDisposition, final String mimeType,
                             final long contentLength) {
        if (activity == null) {
            return;
        }
        // WebView 回调通常在主线程；若调用方在子线程，切回主线程以保证 Toast 可用。
        if (Looper.myLooper() != Looper.getMainLooper()) {
            activity.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    start(activity, url, userAgent, contentDisposition, mimeType, contentLength);
                }
            });
            return;
        }

        if (TextUtils.isEmpty(url)) {
            toast(activity, "下载失败：缺少下载链接");
            return;
        }
        if (isInMemoryUrl(url)) {
            toast(activity, "该文件无法下载：blob/data 链接只存在于网页内存中");
            return;
        }

        DownloadManager manager = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
        if (manager == null) {
            toast(activity, "下载失败：系统下载服务不可用");
            return;
        }

        final String fileName = buildFileName(url, contentDisposition, mimeType);
        String normalizedMimeType = normalizeMimeType(mimeType);

        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setTitle(fileName);
            if (!TextUtils.isEmpty(userAgent)) {
                request.addRequestHeader("User-Agent", userAgent);
            }
            if (normalizedMimeType != null) {
                request.setMimeType(normalizedMimeType);
            }
            request.setAllowedOverMetered(true);
            request.setAllowedOverRoaming(false);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
                manager.enqueue(request);
                toast(activity, "开始下载：" + fileName + "\n保存到系统“下载”目录");
            } else {
                request.setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, fileName);
                manager.enqueue(request);
                File directory = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                String location = directory != null
                        ? new File(directory, fileName).getAbsolutePath()
                        : "应用专属下载目录";
                toast(activity, "开始下载：" + fileName + "\n保存至：" + location);
            }
        } catch (IllegalArgumentException | SecurityException | IllegalStateException e) {
            toast(activity, "下载失败：" + fileName);
        }
    }

    // ---------------------------------------------------------------- 文件名解析

    /**
     * 组装文件名：Content-Disposition → URL 最后一段 → “download”，
     * 清理非法字符并补齐扩展名。
     */
    private static String buildFileName(String url, String contentDisposition, String mimeType) {
        String name = fileNameFromContentDisposition(contentDisposition);
        if (TextUtils.isEmpty(name)) {
            name = fileNameFromUrl(url);
        }
        name = sanitizeFileName(name);
        if (TextUtils.isEmpty(name)) {
            name = FALLBACK_NAME;
        }
        if (extensionOf(name) == null) {
            String extension = extensionFromMimeType(mimeType);
            name = name + "." + (extension != null ? extension : FALLBACK_EXTENSION);
        }
        return capLength(name, MAX_FILE_NAME_LENGTH);
    }

    /** 解析 RFC 6266 的 filename*=（优先）与 filename=。 */
    private static String fileNameFromContentDisposition(String header) {
        if (TextUtils.isEmpty(header)) {
            return null;
        }
        int extendedIndex = indexOfIgnoreCase(header, "filename*=");
        if (extendedIndex >= 0) {
            String value = substringParameter(header, extendedIndex + "filename*=".length());
            value = stripQuotes(value);
            // ext-value 形如 UTF-8''%E4%B8%AD%E6%96%87.pdf，去掉 charset'lang' 前缀。
            int firstQuote = value.indexOf('\'');
            if (firstQuote >= 0) {
                int secondQuote = value.indexOf('\'', firstQuote + 1);
                if (secondQuote > firstQuote) {
                    value = value.substring(secondQuote + 1);
                }
            }
            value = decodeUriComponent(value);
            if (!TextUtils.isEmpty(value)) {
                return value;
            }
        }

        int plainIndex = indexOfIgnoreCase(header, "filename=");
        if (plainIndex >= 0) {
            String value = substringParameter(header, plainIndex + "filename=".length());
            value = stripQuotes(value);
            value = unescapeQuoted(value);
            if (!TextUtils.isEmpty(value)) {
                return value;
            }
        }
        return null;
    }

    /** 不依赖 Locale 的长度会变化的 toLowerCase()，直接做区域大小写比较。 */
    private static int indexOfIgnoreCase(String source, String target) {
        int last = source.length() - target.length();
        for (int i = 0; i <= last; i++) {
            if (source.regionMatches(true, i, target, 0, target.length())) {
                return i;
            }
        }
        return -1;
    }

    /** 截取参数值到下一个分号（忽略引号内的分号）。 */
    private static String substringParameter(String header, int start) {
        boolean quoted = false;
        int end = header.length();
        for (int i = start; i < header.length(); i++) {
            char c = header.charAt(i);
            if (c == '"') {
                quoted = !quoted;
            } else if (c == ';' && !quoted) {
                end = i;
                break;
            }
        }
        return header.substring(start, end).trim();
    }

    private static String stripQuotes(String value) {
        String trimmed = value.trim();
        if (trimmed.length() >= 2) {
            char first = trimmed.charAt(0);
            char last = trimmed.charAt(trimmed.length() - 1);
            if ((first == '"' || first == '\'') && last == first) {
                return trimmed.substring(1, trimmed.length() - 1).trim();
            }
        }
        return trimmed;
    }

    private static String unescapeQuoted(String value) {
        if (value.indexOf('\\') < 0) {
            return value;
        }
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                builder.append(value.charAt(++i));
            } else {
                builder.append(c);
            }
        }
        return builder.toString();
    }

    /** 取 URL 路径最后一段并解码。 */
    private static String fileNameFromUrl(String url) {
        String value = url;
        int query = value.indexOf('?');
        if (query >= 0) {
            value = value.substring(0, query);
        }
        int fragment = value.indexOf('#');
        if (fragment >= 0) {
            value = value.substring(0, fragment);
        }
        int slash = value.lastIndexOf('/');
        String segment = slash >= 0 ? value.substring(slash + 1) : value;
        segment = decodeUriComponent(segment);
        return TextUtils.isEmpty(segment) ? FALLBACK_NAME : segment;
    }

    /** 去掉路径、替换 Windows/Android 文件名非法字符与控制字符。 */
    private static String sanitizeFileName(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        int slash = Math.max(value.lastIndexOf('/'), value.lastIndexOf('\\'));
        if (slash >= 0) {
            value = value.substring(slash + 1);
        }
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean illegal = c < 0x20 || c == 0x7F || "\\/:*?\"<>|".indexOf(c) >= 0;
            builder.append(illegal ? '_' : c);
        }
        String result = builder.toString().trim();
        int end = result.length();
        // Windows 文件名不能以点或空格结尾。
        while (end > 0 && (result.charAt(end - 1) == '.' || result.charAt(end - 1) == ' ')) {
            end--;
        }
        result = result.substring(0, end);
        if (".".equals(result) || "..".equals(result)) {
            return "";
        }
        return result;
    }

    private static String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot == name.length() - 1) {
            return null;
        }
        return name.substring(dot + 1);
    }

    private static String extensionFromMimeType(String mimeType) {
        String normalized = normalizeMimeType(mimeType);
        if (normalized == null) {
            return null;
        }
        String extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(normalized);
        return TextUtils.isEmpty(extension) ? null : extension;
    }

    /** 去掉参数并校验 MIME 形态；无效时返回 null。 */
    private static String normalizeMimeType(String raw) {
        if (raw == null) {
            return null;
        }
        String mime = raw.trim();
        int semicolon = mime.indexOf(';');
        if (semicolon >= 0) {
            mime = mime.substring(0, semicolon).trim();
        }
        if (mime.isEmpty() || mime.startsWith("/") || mime.endsWith("/")) {
            return null;
        }
        boolean hasSlash = false;
        for (int i = 0; i < mime.length(); i++) {
            char c = mime.charAt(i);
            if (c == '/') {
                if (hasSlash) {
                    return null;
                }
                hasSlash = true;
            } else if (!(Character.isLetterOrDigit(c) || c == '.' || c == '+' || c == '-'
                    || c == '_')) {
                return null;
            }
        }
        return hasSlash ? mime : null;
    }

    /** 保留扩展名的前提下把文件名截到上限。 */
    private static String capLength(String name, int maxLength) {
        if (name.length() <= maxLength) {
            return name;
        }
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        if (extension.length() > 16) {
            base = name;
            extension = "";
        }
        int baseLimit = Math.max(1, maxLength - extension.length());
        if (base.length() > baseLimit) {
            base = base.substring(0, baseLimit);
        }
        return base + extension;
    }

    private static String decodeUriComponent(String value) {
        try {
            // 路径/文件名中的 '+' 是字面量，不按 form-urlencoded 转空格。
            return URLDecoder.decode(value.replace("+", "%2B"), "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return value;
        } catch (IllegalArgumentException e) {
            return value;
        }
    }

    private static boolean isInMemoryUrl(String url) {
        String lower = url.trim().toLowerCase(Locale.US);
        return lower.startsWith("blob:") || lower.startsWith("data:");
    }

    private static void toast(Activity activity, String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
