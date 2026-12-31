package com.example.bbettercalendar.ui.common.widget;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bbettercalendar.R;

/** Raya {@code bb_divider} encima de cada fila; {@code first}: también encima de la primera. */
public final class RowDividers extends RecyclerView.ItemDecoration {

    private final Paint line = new Paint();
    private final int height;
    private final boolean first;

    public RowDividers(@NonNull RecyclerView list, boolean first) {
        this.first = first;
        height = list.getResources().getDimensionPixelSize(R.dimen.widget_hairline);
        line.setColor(ContextCompat.getColor(list.getContext(), R.color.bb_divider));
    }

    @Override
    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView list, @NonNull RecyclerView.State state) {
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            if (!first && list.getChildAdapterPosition(row) == 0) continue;
            float top = row.getTop() + row.getTranslationY();
            canvas.drawRect(row.getLeft(), top, row.getRight(), top + height, line);
        }
    }
}
