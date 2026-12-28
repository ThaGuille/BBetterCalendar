package com.example.bbettercalendar.ui.blocking;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.limits.RuleDraft;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.ui.common.widget.LimitLineView;

import java.util.List;

/**
 * Una app de «Por app», con regla o sin ella. Siempre enseña su uso de hoy y su media. Tocar la app abre
 * su detalle; tocar la flecha o sus límites abre el editor en la propia fila.
 */
class BlockingAppRowView extends LinearLayout {

    interface Listener {
        void onOpenDetail(String target);

        void onToggle(String target);

        void onLimit(String target);

        void onLimitsChanged(String target, RuleDraft draft);

        void onMoreOptions(String target);

        void onRemoveRule(String target);
    }

    private final View app;
    private final ImageView icon;
    private final TextView name;
    private final View paused;
    private final TextView usage;
    private final ImageButton toggle;
    private final View limit;
    private final LinearLayout lines;
    private final View editor;
    private final LimitEditorView limits;
    private final BlockingTexts texts;
    private String target;

    BlockingAppRowView(@NonNull Context context, @NonNull Listener listener) {
        super(context);
        setOrientation(VERTICAL);
        inflate(context, R.layout.view_blocking_app_row, this);
        texts = new BlockingTexts(context);
        app = findViewById(R.id.blockingRowApp);
        icon = findViewById(R.id.blockingRowIcon);
        name = findViewById(R.id.blockingRowName);
        paused = findViewById(R.id.blockingRowPaused);
        usage = findViewById(R.id.blockingRowUsage);
        toggle = findViewById(R.id.blockingRowToggle);
        limit = findViewById(R.id.blockingRowLimit);
        lines = findViewById(R.id.blockingRowLines);
        editor = findViewById(R.id.blockingRowEditor);
        limits = findViewById(R.id.blockingRowLimits);
        app.setOnClickListener(v -> listener.onOpenDetail(target));
        toggle.setOnClickListener(v -> listener.onToggle(target));
        lines.setOnClickListener(v -> listener.onToggle(target));
        limit.setOnClickListener(v -> listener.onLimit(target));
        limits.setListener(draft -> listener.onLimitsChanged(target, draft));
        findViewById(R.id.blockingRowMore).setOnClickListener(v -> listener.onMoreOptions(target));
        findViewById(R.id.blockingRowRemove).setOnClickListener(v -> listener.onRemoveRule(target));
    }

    void bind(@NonNull BlockingState.Row row, @Nullable Drawable appIcon, boolean usageAccess, boolean open) {
        target = row.target;
        icon.setImageDrawable(appIcon);
        name.setText(row.label);
        paused.setVisibility(row.isPaused() ? VISIBLE : GONE);
        String used = texts.usage(row, usageAccess);
        usage.setText(used);
        app.setContentDescription(getResources().getString(R.string.blocking_detail_cd, row.label, used));

        RuleSpec rule = row.rule;
        limit.setVisibility(rule == null ? VISIBLE : GONE);
        limit.setContentDescription(getResources().getString(R.string.blocking_limit_app_cd, row.label));
        toggle.setVisibility(rule == null ? GONE : VISIBLE);
        toggle.setRotation(open ? 180f : 0f);
        toggle.setContentDescription(getResources().getString(open ? R.string.blocking_close_limits_cd
                : R.string.blocking_edit_limits_cd, row.label));
        lines.setVisibility(rule == null ? GONE : VISIBLE);
        bindLines(lines, row.lines, texts, false);
        boolean editing = open && rule != null;
        editor.setVisibility(editing ? VISIBLE : GONE);
        if (editing) limits.bind(RuleDraft.of(rule), row.isPaused());
    }

    /** Pinta las líneas de límite reutilizando las vistas que ya haya. */
    static void bindLines(@NonNull ViewGroup parent, @NonNull List<BlockingState.Line> lines,
                          @NonNull BlockingTexts texts, boolean big) {
        while (parent.getChildCount() > lines.size()) parent.removeViewAt(parent.getChildCount() - 1);
        int gap = parent.getResources().getDimensionPixelSize(
                big ? R.dimen.blocking_line_gap_big : R.dimen.blocking_line_gap);
        while (parent.getChildCount() < lines.size()) {
            LimitLineView line = new LimitLineView(parent.getContext());
            line.setBig(big);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = gap;
            parent.addView(line, lp);
        }
        for (int i = 0; i < lines.size(); i++) {
            BlockingState.Line l = lines.get(i);
            LimitLineView.Tone tone = l.kind == BlockingState.Kind.PAUSED ? LimitLineView.Tone.PAUSED
                    : l.kind == BlockingState.Kind.WOULD || l.kind == BlockingState.Kind.IDLE
                    ? LimitLineView.Tone.OFF : LimitLineView.Tone.NORMAL;
            ((LimitLineView) parent.getChildAt(i)).bind(texts.rule(l.limit), texts.state(l, big),
                    l.progress, tone);
        }
    }
}
