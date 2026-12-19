package news.aihot.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.webkit.MimeTypeMap;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 处理 WebView 中 {@code <input type="file">} 的文件选择：仅使用系统
 * {@link Intent#ACTION_GET_CONTENT}，不需要任何权限，也不依赖 FileProvider。
 */
public final class FileChooser {

    /** 文件选择请求码，由 Activity 的 onActivityResult 转发给本类。 */
    public static final int REQUEST_CODE = 0x51A7;

    private final Activity activity;
    private ValueCallback<Uri[]> pendingCallback;

    public FileChooser(Activity activity) {
        this.activity = activity;
    }

    /** 打开系统文件选择器；前一个未完成的请求会先以 null 结束。 */
    public void open(WebChromeClient.FileChooserParams params, ValueCallback<Uri[]> callback) {
        completePending(null);
        if (callback == null) {
            return;
        }
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            callback.onReceiveValue(null);
            return;
        }

        Intent contentIntent = new Intent(Intent.ACTION_GET_CONTENT);
        contentIntent.addCategory(Intent.CATEGORY_OPENABLE);

        boolean multiple = params != null
                && params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;
        if (multiple) {
            contentIntent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        applyAcceptTypes(contentIntent, params == null ? null : params.getAcceptTypes());

        Intent chooser = Intent.createChooser(contentIntent, "选择文件");
        pendingCallback = callback;
        try {
            activity.startActivityForResult(chooser, REQUEST_CODE);
        } catch (ActivityNotFoundException e) {
            pendingCallback = null;
            callback.onReceiveValue(null);
            Toast.makeText(activity, "没有可用的文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * 处理 onActivityResult。只有本类的请求码返回 true，回调最多被调用一次。
     */
    public boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_CODE) {
            return false;
        }
        ValueCallback<Uri[]> callback = pendingCallback;
        pendingCallback = null;
        if (callback == null) {
            // 已被 cancel() 或新的 open() 处理过，这里只消费结果。
            return true;
        }
        Uri[] result = null;
        if (resultCode == Activity.RESULT_OK && data != null) {
            result = extractUris(data);
        }
        callback.onReceiveValue(result);
        return true;
    }

    /** 页面切换等场景下取消待处理请求，回调收到 null。 */
    public void cancel() {
        completePending(null);
    }

    private void completePending(Uri[] value) {
        ValueCallback<Uri[]> callback = pendingCallback;
        pendingCallback = null;
        if (callback != null) {
            callback.onReceiveValue(value);
        }
    }

    /**
     * accept 类型映射：".pdf" → "application/pdf"；"image/*" 等 MIME 原样保留；
     * 为空或无法映射时回退到 "*&#47;*"。
     */
    private static void applyAcceptTypes(Intent intent, String[] acceptTypes) {
        Set<String> mimeTypes = new LinkedHashSet<>();
        if (acceptTypes != null) {
            for (String acceptType : acceptTypes) {
                if (acceptType == null) {
                    continue;
                }
                String token = acceptType.trim();
                if (token.isEmpty()) {
                    continue;
                }
                if (token.startsWith(".")) {
                    String extension = token.substring(1).toLowerCase(Locale.ROOT);
                    String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
                    if (mime != null) {
                        mimeTypes.add(mime);
                    }
                } else if (token.indexOf('/') > 0) {
                    mimeTypes.add(token);
                }
            }
        }
        if (mimeTypes.isEmpty()) {
            intent.setType("*/*");
        } else if (mimeTypes.size() == 1) {
            intent.setType(mimeTypes.iterator().next());
        } else {
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes.toArray(new String[0]));
        }
    }

    /** 多选优先取 ClipData，单选退回 data.getData()。 */
    private static Uri[] extractUris(Intent data) {
        ArrayList<Uri> uris = new ArrayList<>();
        ClipData clipData = data.getClipData();
        if (clipData != null) {
            for (int i = 0; i < clipData.getItemCount(); i++) {
                Uri uri = clipData.getItemAt(i).getUri();
                if (uri != null && !uris.contains(uri)) {
                    uris.add(uri);
                }
            }
        }
        if (uris.isEmpty()) {
            Uri single = data.getData();
            if (single != null) {
                uris.add(single);
            }
        }
        return uris.isEmpty() ? null : uris.toArray(new Uri[0]);
    }
}
