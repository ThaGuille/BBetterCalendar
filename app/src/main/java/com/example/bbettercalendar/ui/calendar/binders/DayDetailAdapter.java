package com.example.bbettercalendar.ui.calendar.binders;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.ui.calendar.domain.CalendarItem;
import com.example.bbettercalendar.ui.calendar.domain.DeviceRef;
import com.example.bbettercalendar.ui.calendar.domain.TaskDeadlineItemMapper;
import com.example.bbettercalendar.ui.calendar.domain.WeekAgenda;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DayDetailAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_ALL_DAY = 0;
    private static final int TYPE_ITEM = 1;

    public interface OnItemClickListener {
        void onItemClick(CalendarItem item);
    }

    private List<WeekAgenda.Row> rows = Collections.emptyList();
    private OnItemClickListener listener;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }

    public void submitList(@NonNull List<CalendarItem> newItems) {
        // Franja "Todo el dia" + sus eventos, luego los que tienen hora (mismas filas que Semana).
        this.rows = WeekAgenda.dayRows(LocalDate.now(), newItems);
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).kind == WeekAgenda.Kind.ALL_DAY ? TYPE_ALL_DAY : TYPE_ITEM;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == TYPE_ALL_DAY) return createAllDay(parent);
        return VH.create(parent);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        WeekAgenda.Row row = rows.get(position);
        if (holder instanceof VH && row.item != null) {
            ((VH) holder).bind(row.item, timeFormat, listener);
        }
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    /** Rotulo "Todo el dia" (item_day_all_day); lo usan Mes y Semana. */
    static RecyclerView.ViewHolder createAllDay(@NonNull ViewGroup parent) {
        return new RecyclerView.ViewHolder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_day_all_day, parent, false)) {};
    }

    /**
     * "Evento · 2 h": tipo + duración (sin duración, sólo el tipo). Un evento del móvil lleva el
     * nombre de su calendario en lugar del tipo; el de día completo no muestra duración.
     */
    static String metaFor(Context ctx, CalendarItem item) {
        String type = typeLabel(ctx, item.getType());
        // La entrega de una tarea se distingue de la de un proyecto en el texto (la marca es la misma).
        if (TaskDeadlineItemMapper.isTaskDeadline(item)) {
            type = ctx.getString(R.string.calendar_task_deadline);
        }
        DeviceRef device = item.getDevice();
        if (device != null && device.calendarName != null && !device.calendarName.isEmpty()) {
            type = device.calendarName;
        }
        long minutes = item.durationMinutes();
        if (item.isAllDay() || minutes <= 0) return type;
        return ctx.getString(R.string.calendar_agenda_meta, type, formatDuration(ctx, minutes));
    }

    static String typeLabel(Context ctx, CalendarItem.Type type) {
        switch (type) {
            case TASK: return ctx.getString(R.string.calendar_legend_task);
            case DEADLINE: return ctx.getString(R.string.calendar_legend_deadline);
            case REMINDER: return ctx.getString(R.string.calendar_type_reminder);
            case EVENT:
            default: return ctx.getString(R.string.calendar_legend_event);
        }
    }

    /** "30 min" / "2 h" / "1 h 30 m". */
    public static String formatDuration(Context ctx, long minutes) {
        long h = minutes / 60;
        long m = minutes % 60;
        if (h == 0) return ctx.getString(R.string.calendar_duration_min, (int) m);
        if (m == 0) return ctx.getString(R.string.calendar_duration_h, (int) h);
        return ctx.getString(R.string.calendar_duration_h_min, (int) h, (int) m);
    }

    /**
     * Fila de un elemento (item_day_event): hora, barra, título y "Tipo · duración". La comparten la
     * agenda del día (Mes) y la agenda de la semana ({@link WeekAgendaAdapter}). El tipo se lee en el
     * texto, no en el color: la barra es neutra salvo en la entrega, que también tiñe su etiqueta.
     */
    static class VH extends RecyclerView.ViewHolder {
        final View swatch;
        final TextView title;
        final TextView meta;
        final TextView time;

        VH(@NonNull View itemView) {
            super(itemView);
            swatch = itemView.findViewById(R.id.eventColorSwatch);
            title = itemView.findViewById(R.id.eventTitle);
            meta = itemView.findViewById(R.id.eventMeta);
            time = itemView.findViewById(R.id.eventTime);
        }

        static VH create(@NonNull ViewGroup parent) {
            return new VH(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_day_event, parent, false));
        }

        void bind(@NonNull CalendarItem item, @NonNull SimpleDateFormat timeFormat,
                  @Nullable OnItemClickListener listener) {
            Context ctx = itemView.getContext();
            boolean deadline = item.getType() == CalendarItem.Type.DEADLINE;
            title.setText(item.getTitle() != null && !item.getTitle().isEmpty()
                    ? item.getTitle()
                    : ctx.getString(R.string.calendar_untitled));
            meta.setText(metaFor(ctx, item));
            meta.setTextColor(ContextCompat.getColor(ctx,
                    deadline ? R.color.calendar_item_deadline : R.color.bb_on_surface_muted));
            time.setText(deadline || item.isAllDay() ? "" : timeFormat.format(new Date(item.getStartMillis())));
            ViewCompat.setBackgroundTintList(swatch, ColorStateList.valueOf(item.getColorArgb()));
            itemView.setOnClickListener(v -> {
                if (listener != null) listener.onItemClick(item);
            });
        }
    }
}
