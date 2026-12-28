package com.example.bbettercalendar.ui.common.widget;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.bbettercalendar.R;

/**
 * Row of small facts that goes on in the next line when it does not fit (task meta, project summary): with a
 * plain LinearLayout the last ones were cut with long texts or a large font. The children of a line are
 * centred vertically; {@code GONE} children take no gap.
 */
public class WrapRowLayout extends ViewGroup {

    private final int gapH;
    private final int gapV;

    public WrapRowLayout(@NonNull Context context) {
        this(context, null);
    }

    public WrapRowLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.WrapRowLayout);
        try {
            gapH = a.getDimensionPixelSize(R.styleable.WrapRowLayout_wrapGapH, 0);
            gapV = a.getDimensionPixelSize(R.styleable.WrapRowLayout_wrapGapV, 0);
        } finally {
            a.recycle();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        boolean bounded = MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED;
        int available = bounded
                ? Math.max(0, MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight())
                : Integer.MAX_VALUE;
        int lineWidth = 0;
        int lineHeight = 0;
        int widest = 0;
        int height = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            measureChild(child, widthMeasureSpec, heightMeasureSpec);
            int w = child.getMeasuredWidth();
            if (lineWidth > 0 && lineWidth + gapH + w > available) {
                widest = Math.max(widest, lineWidth);
                height += lineHeight + gapV;
                lineWidth = 0;
                lineHeight = 0;
            }
            lineWidth += lineWidth > 0 ? gapH + w : w;
            lineHeight = Math.max(lineHeight, child.getMeasuredHeight());
        }
        widest = Math.max(widest, lineWidth);
        height += lineHeight;
        setMeasuredDimension(
                resolveSize(widest + getPaddingLeft() + getPaddingRight(), widthMeasureSpec),
                resolveSize(height + getPaddingTop() + getPaddingBottom(), heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int available = r - l - getPaddingLeft() - getPaddingRight();
        int top = getPaddingTop();
        int first = 0;
        while (first < getChildCount()) {
            // One line: from first to end (exclusive), as onMeasure broke it.
            int lineWidth = 0;
            int lineHeight = 0;
            int end = first;
            for (; end < getChildCount(); end++) {
                View child = getChildAt(end);
                if (child.getVisibility() == GONE) continue;
                int w = child.getMeasuredWidth();
                if (lineWidth > 0 && lineWidth + gapH + w > available) break;
                lineWidth += lineWidth > 0 ? gapH + w : w;
                lineHeight = Math.max(lineHeight, child.getMeasuredHeight());
            }
            layoutLine(first, end, top, lineHeight, r - l);
            top += lineHeight + gapV;
            first = end;
        }
    }

    private void layoutLine(int first, int end, int top, int lineHeight, int width) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        int x = rtl ? width - getPaddingRight() : getPaddingLeft();
        for (int i = first; i < end; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            int w = child.getMeasuredWidth();
            int h = child.getMeasuredHeight();
            int childTop = top + (lineHeight - h) / 2;
            int left = rtl ? x - w : x;
            child.layout(left, childTop, left + w, childTop + h);
            x = rtl ? x - w - gapH : x + w + gapH;
        }
    }
}
