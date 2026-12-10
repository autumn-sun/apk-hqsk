package gc.cp.jsj.feature.recipe.common.widget;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Wrapping tags with real horizontal and vertical gaps, including large font sizes. */
public final class FlowLayout extends ViewGroup {
    private final int gap;
    public FlowLayout(Context context) { this(context, null); }
    public FlowLayout(Context context, android.util.AttributeSet attributes) { super(context, attributes); gap = Math.round(10 * getResources().getDisplayMetrics().density); }
    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec), available = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        int x = 0, y = getPaddingTop(), line = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i); if (child.getVisibility() == GONE) continue;
            child.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int w = child.getMeasuredWidth(), h = child.getMeasuredHeight();
            if (x > 0 && x + w > available) { y += line + gap; x = 0; line = 0; }
            x += w + gap; line = Math.max(line, h);
        }
        setMeasuredDimension(resolveSize(width, widthSpec), resolveSize(y + line + getPaddingBottom(), heightSpec));
    }
    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int available = getWidth() - getPaddingLeft() - getPaddingRight(), x = 0, y = getPaddingTop(), line = 0;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i); if (child.getVisibility() == GONE) continue;
            int w = child.getMeasuredWidth(), h = child.getMeasuredHeight();
            if (x > 0 && x + w > available) { y += line + gap; x = 0; line = 0; }
            int start = rtl ? getWidth() - getPaddingRight() - x - w : getPaddingLeft() + x;
            child.layout(start, y, start + w, y + h); x += w + gap; line = Math.max(line, h);
        }
    }
}
