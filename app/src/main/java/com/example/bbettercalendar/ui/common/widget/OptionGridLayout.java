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
 * Options of a picker in columns of the same width. Chips of free width left ragged rows with a lone option
 * at the end; here every row lines up. {@code optionColumns} is the most columns it uses: when a text does
 * not fit (narrow phone, large font), or the last row would hold a single option, it drops columns, down to
 * {@code optionMinColumns}. {@code GONE} children leave no hole.
 */
public class OptionGridLayout extends ViewGroup {

    private int maxColumns;
    private int minColumns;
    private int gap;
    private int columns = 1;

    public OptionGridLayout(@NonNull Context context) {
        this(context, null);
    }

    public OptionGridLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.OptionGridLayout);
        try {
            maxColumns = Math.max(1, a.getInt(R.styleable.OptionGridLayout_optionColumns, 3));
            minColumns = Math.max(1, a.getInt(R.styleable.OptionGridLayout_optionMinColumns, 1));
            gap = a.getDimensionPixelSize(R.styleable.OptionGridLayout_optionGap, 0);
        } finally {
            a.recycle();
        }
    }

    /** The same as the attributes, for grids made in code. */
    public void setGrid(int min, int max, int gapPx) {
        minColumns = Math.max(1, min);
        maxColumns = Math.max(minColumns, max);
        gap = gapPx;
        requestLayout();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int available = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        int free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        int widest = 0;
        int visible = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            child.measure(free, free);
            widest = Math.max(widest, child.getMeasuredWidth());
            visible++;
        }
        columns = columnsFor(visible, available, widest, gap, minColumns, maxColumns);
        int cell = MeasureSpec.makeMeasureSpec(cellWidth(available), MeasureSpec.EXACTLY);
        int height = 0;
        int lineHeight = 0;
        int at = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            child.measure(cell, free);
            if (at > 0 && at % columns == 0) {
                height += lineHeight;
                lineHeight = 0;
            }
            lineHeight = Math.max(lineHeight, child.getMeasuredHeight());
            at++;
        }
        height += visible == 0 ? 0 : lineHeight;
        setMeasuredDimension(width,
                resolveSize(height + getPaddingTop() + getPaddingBottom(), heightMeasureSpec));
    }

    /**
     * The most columns, from {@code max} down to {@code min}, in which the widest option fits and the last row
     * has more than one option (with two columns or fewer a lone one cannot be avoided).
     */
    static int columnsFor(int count, int available, int widest, int gap, int min, int max) {
        for (int n = max; n > min; n--) {
            boolean fits = (available - gap * (n - 1)) / n >= widest;
            boolean lone = n > 2 && count > n && count % n == 1;
            if (fits && !lone) return n;
        }
        return min;
    }

    private int cellWidth(int available) {
        return Math.max(0, (available - gap * (columns - 1)) / columns);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        int cell = cellWidth(r - l - getPaddingLeft() - getPaddingRight());
        int top = getPaddingTop();
        int lineHeight = 0;
        int at = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            int column = at % columns;
            if (at > 0 && column == 0) {
                top += lineHeight;
                lineHeight = 0;
            }
            int offset = column * (cell + gap);
            int left = rtl ? r - l - getPaddingRight() - offset - cell : getPaddingLeft() + offset;
            child.layout(left, top, left + cell, top + child.getMeasuredHeight());
            lineHeight = Math.max(lineHeight, child.getMeasuredHeight());
            at++;
        }
    }
}
