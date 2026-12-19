package news.aihot.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;

/**
 * 原生下拉刷新容器：内部持有唯一的 WebView 内容子 View 和一个自绘的指示器。
 *
 * <p>只在下述条件全部满足时接管手势：未在刷新、允许下拉、单指、内容已到顶
 * （{@code canScrollVertically(-1) == false}）、纵向向下且超过 touch slop、|dy| &gt; |dx|。
 * 横向或向上手势一律不拦截。接管时由 ViewGroup 框架自动给内容子 View 派发
 * ACTION_CANCEL（onInterceptTouchEvent 返回 true）。</p>
 *
 * <p>边到边适配：本容器自身不加任何 padding，指示器固定在布局顶部下方约 8dp；
 * 状态栏等 inset 由外层根布局负责。</p>
 */
public class PullToRefreshLayout extends FrameLayout {

    /** 刷新回调。 */
    public interface OnRefreshListener {
        void onRefresh();
    }

    /** 下拉最大内容位移（dp）。 */
    private static final float MAX_DRAG_DP = 120f;
    /** 触发刷新的位移阈值（dp）。 */
    private static final float THRESHOLD_DP = 64f;
    /** 橡皮筋阻尼系数：offset = pullDistance * 0.55。 */
    private static final float RESISTANCE = 0.55f;
    /** 指示器圆心的上边距（dp）。 */
    private static final float INDICATOR_TOP_DP = 8f;
    /** 指示器圆半径（dp）。 */
    private static final float CIRCLE_RADIUS_DP = 16f;
    /** 刷新时内容停留的位移：8 + 32 + 8 = 48dp。 */
    private static final float REFRESH_HOLD_DP = INDICATOR_TOP_DP + CIRCLE_RADIUS_DP * 2f + 8f;
    /** 回弹/发光动画时长。 */
    private static final int SETTLE_DURATION_MS = 240;
    /** 刷新指示器至少完整转一圈的时间（900ms 一圈 + 一点余量）。 */
    private static final long MIN_REFRESH_MS = 1000L;
    /** 无主题色时的兜底颜色。 */
    private static final int DEFAULT_ACCENT_COLOR = 0xFF3B82F6;
    private static final int DEFAULT_BACKGROUND_COLOR = 0xFFFFFFFF;

    private final float touchSlop;
    private final float maxDragOffset;
    private final float refreshThreshold;
    private final float refreshHoldOffset;
    private final DecelerateInterpolator settleInterpolator = new DecelerateInterpolator(1.6f);
    private final Indicator indicator;

    private View contentView;
    private OnRefreshListener refreshListener;

    private boolean refreshing;
    private boolean pullEnabled = true;
    private boolean dragging;
    private long refreshStartedAt;
    private boolean stopScheduled;
    private final Runnable stopRunnable = new Runnable() {
        @Override
        public void run() {
            stopScheduled = false;
            finishRefresh();
        }
    };

    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private float downX;
    private float downY;
    private float dragOffset;

    private ValueAnimator settleAnimator;

    public PullToRefreshLayout(Context context) {
        this(context, null);
    }

    public PullToRefreshLayout(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public PullToRefreshLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        maxDragOffset = dp(context, MAX_DRAG_DP);
        refreshThreshold = dp(context, THRESHOLD_DP);
        refreshHoldOffset = dp(context, REFRESH_HOLD_DP);

        indicator = new Indicator(context);
        FrameLayout.LayoutParams indicatorParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round(dp(context, CIRCLE_RADIUS_DP * 2f)),
                Gravity.TOP);
        indicatorParams.topMargin = Math.round(dp(context, INDICATOR_TOP_DP));
        addView(indicator, indicatorParams);

        // 指示器始终画在内容之上，即使它先被添加（WebView 后加）。
        setChildrenDrawingOrderEnabled(true);

        indicator.setColors(
                resolveThemeColor(context, android.R.attr.colorAccent, DEFAULT_ACCENT_COLOR),
                resolveThemeColor(context, android.R.attr.colorBackground, DEFAULT_BACKGROUND_COLOR));
        indicator.setAlpha(0f);
    }

    /** 设置刷新监听。 */
    public void setOnRefreshListener(OnRefreshListener listener) {
        refreshListener = listener;
    }

    /**
     * true：保持指示器可见并旋转（reload 开始时调用）；false：让内容与指示器回位。
     * 重复调用 true 不产生任何效果。
     */
    public void setRefreshing(boolean refreshing) {
        if (refreshing) {
            if (this.refreshing) return;
            beginRefreshing();
            return;
        }
        if (!this.refreshing) return;
        // A reload can finish in a few hundred ms (cache hit). Keep the indicator spinning for one
        // full turn so the refresh reads as a deliberate action instead of a flash.
        long elapsed = SystemClock.elapsedRealtime() - refreshStartedAt;
        long remaining = MIN_REFRESH_MS - elapsed;
        if (remaining > 0) {
            if (!stopScheduled) {
                stopScheduled = true;
                postDelayed(stopRunnable, remaining);
            }
            return;
        }
        finishRefresh();
    }

    private void beginRefreshing() {
        refreshing = true;
        refreshStartedAt = SystemClock.elapsedRealtime();
        stopScheduled = false;
        removeCallbacks(stopRunnable);
        dragging = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        requestParentDisallowIntercept(false);
        indicator.setSpinning(true);
        updateIndicator();
        animateOffsetTo(refreshHoldOffset);
    }

    private void finishRefresh() {
        removeCallbacks(stopRunnable);
        stopScheduled = false;
        if (!refreshing) return;
        refreshing = false;
        dragging = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        requestParentDisallowIntercept(false);
        indicator.setSpinning(false);
        animateOffsetTo(0f);
    }

    public boolean isRefreshing() {
        return refreshing;
    }

    /** 设置指示器圆弧色与圆底背景色。 */
    public void setColors(int accentColor, int backgroundColor) {
        indicator.setColors(accentColor, backgroundColor);
    }

    /** 网页弹层/抽屉打开时传 false，暂时禁用下拉刷新。 */
    public void setPullEnabled(boolean enabled) {
        if (pullEnabled == enabled) {
            return;
        }
        pullEnabled = enabled;
        if (!enabled && dragging) {
            abortDrag();
        }
    }

    // ---------------------------------------------------------------- 手势处理

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (!pullEnabled || refreshing) {
            return false;
        }
        final int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                activePointerId = ev.getPointerId(0);
                dragging = false;
                return false;
            case MotionEvent.ACTION_MOVE: {
                if (dragging) {
                    return true;
                }
                if (ev.getPointerCount() > 1) {
                    activePointerId = MotionEvent.INVALID_POINTER_ID;
                    return false;
                }
                int pointerIndex = ev.findPointerIndex(activePointerId);
                if (pointerIndex < 0) {
                    return false;
                }
                float dy = ev.getY(pointerIndex) - downY;
                float dx = ev.getX(pointerIndex) - downX;
                if (dy > touchSlop && dy > Math.abs(dx) && canContentPull()) {
                    // 返回 true 后框架会给内容子 View 补发 ACTION_CANCEL。
                    beginDrag(ev.getY(pointerIndex));
                    requestParentDisallowIntercept(true);
                    updateDrag(ev.getY(pointerIndex));
                    return true;
                }
                return false;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
                // 出现第二根手指：放弃本次下拉判定。
                activePointerId = MotionEvent.INVALID_POINTER_ID;
                return false;
            case MotionEvent.ACTION_POINTER_UP:
                if (ev.getPointerId(ev.getActionIndex()) == activePointerId) {
                    activePointerId = MotionEvent.INVALID_POINTER_ID;
                }
                return false;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                activePointerId = MotionEvent.INVALID_POINTER_ID;
                return false;
            default:
                return false;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!pullEnabled || refreshing) {
            return false;
        }
        final int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                activePointerId = ev.getPointerId(0);
                dragging = false;
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (!dragging) {
                    return false;
                }
                if (ev.getPointerCount() > 1) {
                    abortDrag();
                    return false;
                }
                int pointerIndex = ev.findPointerIndex(activePointerId);
                if (pointerIndex < 0) {
                    abortDrag();
                    return false;
                }
                updateDrag(ev.getY(pointerIndex));
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP:
                abortDrag();
                return false;
            case MotionEvent.ACTION_UP: {
                if (!dragging) {
                    return false;
                }
                dragging = false;
                activePointerId = MotionEvent.INVALID_POINTER_ID;
                requestParentDisallowIntercept(false);
                if (dragOffset >= refreshThreshold) {
                    startRefreshingFromGesture();
                } else {
                    animateOffsetTo(0f);
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                abortDrag();
                return false;
            default:
                return false;
        }
    }

    /** 从当前位移无缝开始拖拽（可能处于回弹动画中）。 */
    private void beginDrag(float currentY) {
        cancelSettleAnimator();
        downY = currentY - dragOffset / RESISTANCE;
        dragging = true;
    }

    /** 根据手指纵坐标刷新内容位移。 */
    private void updateDrag(float currentY) {
        float offset = (currentY - downY) * RESISTANCE;
        if (offset < 0f) {
            offset = 0f;
        }
        if (offset > maxDragOffset) {
            offset = maxDragOffset;
        }
        applyOffset(offset);
    }

    /** 放弃当前拖拽并回位。 */
    private void abortDrag() {
        dragging = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        requestParentDisallowIntercept(false);
        if (!refreshing) {
            animateOffsetTo(0f);
        }
    }

    private void startRefreshingFromGesture() {
        if (!refreshing) beginRefreshing();
        OnRefreshListener listener = refreshListener;
        if (listener != null) {
            listener.onRefresh();
        }
    }

    private boolean canContentPull() {
        View content = contentView;
        return content != null && !content.canScrollVertically(-1);
    }

    private void requestParentDisallowIntercept(boolean disallow) {
        ViewParent parent = getParent();
        if (parent != null) {
            parent.requestDisallowInterceptTouchEvent(disallow);
        }
    }

    // ---------------------------------------------------------------- 位移与动画

    private void applyOffset(float offset) {
        dragOffset = offset;
        View content = contentView;
        if (content != null) {
            content.setTranslationY(offset);
        }
        updateIndicator();
    }

    private void updateIndicator() {
        if (refreshing) {
            indicator.setAlpha(1f);
            indicator.setScaleX(1f);
            indicator.setScaleY(1f);
            indicator.setArrowRotation(0f);
        } else {
            float progress = dragOffset / refreshThreshold;
            if (progress < 0f) {
                progress = 0f;
            } else if (progress > 1f) {
                progress = 1f;
            }
            indicator.setAlpha(progress);
            float scale = 0.55f + 0.45f * progress;
            indicator.setScaleX(scale);
            indicator.setScaleY(scale);
            indicator.setArrowRotation(180f * progress);
        }
        indicator.invalidate();
    }

    private void animateOffsetTo(final float target) {
        cancelSettleAnimator();
        if (Math.abs(dragOffset - target) < 0.5f) {
            applyOffset(target);
            return;
        }
        final ValueAnimator animator = ValueAnimator.ofFloat(dragOffset, target);
        animator.setDuration(SETTLE_DURATION_MS);
        animator.setInterpolator(settleInterpolator);
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                applyOffset((Float) animation.getAnimatedValue());
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean canceled;

            @Override
            public void onAnimationCancel(Animator animation) {
                canceled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (canceled) {
                    return;
                }
                settleAnimator = null;
                applyOffset(target);
            }
        });
        settleAnimator = animator;
        animator.start();
    }

    private void cancelSettleAnimator() {
        ValueAnimator animator = settleAnimator;
        settleAnimator = null;
        if (animator != null) {
            animator.cancel();
        }
    }

    // ---------------------------------------------------------------- 子 View 管理

    @Override
    public void addView(View child, int index, ViewGroup.LayoutParams params) {
        super.addView(child, index, params);
        // 指示器在构造时已加入；之后加入的子 View 即内容（WebView）。
        if (child != indicator) {
            contentView = child;
            if (dragOffset != 0f) {
                child.setTranslationY(dragOffset);
            }
        }
    }

    @Override
    public void onViewRemoved(View child) {
        super.onViewRemoved(child);
        if (child == contentView) {
            contentView = null;
            child.setTranslationY(0f);
            findContentChild();
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        if (contentView == null && getChildCount() > 0) {
            findContentChild();
        }
        super.onLayout(changed, left, top, right, bottom);
    }

    private void findContentChild() {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child != indicator) {
                contentView = child;
                return;
            }
        }
        contentView = null;
    }

    /** 指示器永远最后绘制，避免被内容覆盖。 */
    @Override
    protected int getChildDrawingOrder(int childCount, int drawingPosition) {
        int indicatorIndex = indexOfChild(indicator);
        if (indicatorIndex < 0) {
            return drawingPosition;
        }
        if (drawingPosition == childCount - 1) {
            return indicatorIndex;
        }
        return drawingPosition < indicatorIndex ? drawingPosition : drawingPosition + 1;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (refreshing) {
            indicator.setSpinning(true);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(stopRunnable);
        stopScheduled = false;
        cancelSettleAnimator();
        indicator.setSpinning(false);
        super.onDetachedFromWindow();
    }

    // ---------------------------------------------------------------- 工具方法

    private static float dp(Context context, float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics());
    }

    /** 读取主题色兜底，避免 setColors 之前出现突兀的默认色。 */
    private static int resolveThemeColor(Context context, int attribute, int fallback) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(attribute, value, true)) {
            if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return value.data;
            }
            if (value.resourceId != 0) {
                try {
                    return context.getResources().getColor(value.resourceId, context.getTheme());
                } catch (RuntimeException ignored) {
                    // 资源不可读时用兜底色。
                }
            }
        }
        return fallback;
    }

    // ---------------------------------------------------------------- 指示器

    /**
     * 自绘指示器：下拉时显示随进度旋转的向下箭头，刷新时显示旋转圆弧。
     * 所有绘制对象在构造时创建，onDraw 内不产生分配。
     */
    private static final class Indicator extends View {

        private static final float SPINNER_SWEEP_DEGREES = 270f;
        private static final long SPIN_DURATION_MS = 900L;

        private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrowPath = new Path();
        private final RectF arcBounds = new RectF();
        private final float radius;
        private final float strokeWidth;

        private float arrowRotation;
        private float spinAngle;
        private boolean spinning;
        private ValueAnimator spinAnimator;

        Indicator(Context context) {
            super(context);
            radius = dp(context, CIRCLE_RADIUS_DP);
            strokeWidth = dp(context, 2.5f);

            circlePaint.setStyle(Paint.Style.FILL);
            circlePaint.setColor(DEFAULT_BACKGROUND_COLOR);

            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeWidth(strokeWidth);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setColor(DEFAULT_ACCENT_COLOR);

            arrowPaint.setStyle(Paint.Style.STROKE);
            arrowPaint.setStrokeWidth(dp(context, 2f));
            arrowPaint.setStrokeCap(Paint.Cap.ROUND);
            arrowPaint.setStrokeJoin(Paint.Join.ROUND);
            arrowPaint.setColor(DEFAULT_ACCENT_COLOR);

            float tip = dp(context, 6f);
            float tail = dp(context, -7f);
            float wing = dp(context, 5f);
            float wingY = dp(context, 1f);
            arrowPath.moveTo(0f, tail);
            arrowPath.lineTo(0f, tip);
            arrowPath.moveTo(-wing, wingY);
            arrowPath.lineTo(0f, tip);
            arrowPath.lineTo(wing, wingY);

            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setColors(int accentColor, int backgroundColor) {
            circlePaint.setColor(backgroundColor);
            arcPaint.setColor(accentColor);
            arrowPaint.setColor(accentColor);
            invalidate();
        }

        void setArrowRotation(float rotation) {
            arrowRotation = rotation;
        }

        void setSpinning(boolean value) {
            if (spinning == value) {
                return;
            }
            spinning = value;
            if (value) {
                startSpinAnimation();
            } else {
                stopSpinAnimation();
            }
            invalidate();
        }

        private void startSpinAnimation() {
            if (spinAnimator != null) {
                return;
            }
            spinAnimator = ValueAnimator.ofFloat(0f, 360f);
            spinAnimator.setDuration(SPIN_DURATION_MS);
            spinAnimator.setRepeatCount(ValueAnimator.INFINITE);
            spinAnimator.setInterpolator(new LinearInterpolator());
            spinAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    spinAngle = (Float) animation.getAnimatedValue();
                    invalidate();
                }
            });
            spinAnimator.start();
        }

        private void stopSpinAnimation() {
            ValueAnimator animator = spinAnimator;
            spinAnimator = null;
            if (animator != null) {
                animator.cancel();
            }
            spinAngle = 0f;
        }

        @Override
        protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            super.onSizeChanged(width, height, oldWidth, oldHeight);
            float inset = strokeWidth / 2f;
            float cx = width / 2f;
            float cy = height / 2f;
            arcBounds.set(cx - radius + inset, cy - radius + inset,
                    cx + radius - inset, cy + radius - inset);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int width = getWidth();
            int height = getHeight();
            if (width == 0 || height == 0) {
                return;
            }
            float cx = width / 2f;
            float cy = height / 2f;
            canvas.drawCircle(cx, cy, radius, circlePaint);
            if (spinning) {
                canvas.drawArc(arcBounds, spinAngle, SPINNER_SWEEP_DEGREES, false, arcPaint);
            } else {
                canvas.save();
                canvas.translate(cx, cy);
                canvas.rotate(arrowRotation);
                canvas.drawPath(arrowPath, arrowPaint);
                canvas.restore();
            }
        }
    }
}
