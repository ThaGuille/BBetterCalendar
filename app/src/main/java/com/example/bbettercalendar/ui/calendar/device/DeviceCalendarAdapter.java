package com.example.bbettercalendar.ui.calendar.device;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bbettercalendar.R;

/** Cabeceras de cuenta y filas de calendario (casilla del color del calendario y nombre) de la hoja. */
public class DeviceCalendarAdapter extends ListAdapter<DeviceCalendarRow, RecyclerView.ViewHolder> {

    public interface OnToggle {
        void onToggle(long calendarId, boolean checked);
    }

    private static final DiffUtil.ItemCallback<DeviceCalendarRow> DIFF =
            new DiffUtil.ItemCallback<DeviceCalendarRow>() {
                @Override
                public boolean areItemsTheSame(@NonNull DeviceCalendarRow a, @NonNull DeviceCalendarRow b) {
                    return a.type == b.type && a.calendarId == b.calendarId
                            && (a.type == DeviceCalendarRow.TYPE_CALENDAR || a.title.equals(b.title));
                }

                @Override
                public boolean areContentsTheSame(@NonNull DeviceCalendarRow a, @NonNull DeviceCalendarRow b) {
                    return a.equals(b);
                }
            };

    private final OnToggle listener;

    public DeviceCalendarAdapter(OnToggle listener) {
        super(DIFF);
        this.listener = listener;
    }

    @Override
    public int getItemViewType(int position) {
        return getItem(position).type;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == DeviceCalendarRow.TYPE_HEADER) {
            return new HeaderHolder(inflater.inflate(R.layout.item_device_calendar_header, parent, false));
        }
        return new CalendarHolder(inflater.inflate(R.layout.item_device_calendar, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        DeviceCalendarRow row = getItem(position);
        if (holder instanceof HeaderHolder) {
            ((HeaderHolder) holder).account.setText(row.title);
        } else {
            ((CalendarHolder) holder).bind(row, listener);
        }
    }

    private static final class HeaderHolder extends RecyclerView.ViewHolder {
        final TextView account;

        HeaderHolder(View v) {
            super(v);
            account = (TextView) v;
        }
    }

    private static final class CalendarHolder extends RecyclerView.ViewHolder {
        final TextView name;
        final CheckBox check;
        // Color con el que se hizo el dibujo de la casilla: se rehace solo si cambia.
        private int drawnColor;
        private boolean drawn;

        CalendarHolder(View v) {
            super(v);
            name = v.findViewById(R.id.deviceCalendarName);
            check = v.findViewById(R.id.deviceCalendarCheck);
        }

        void bind(DeviceCalendarRow row, OnToggle listener) {
            name.setText(row.title);
            if (!drawn || drawnColor != row.color) {
                check.setButtonDrawable(checkDrawable(itemView.getContext(), row.color));
                drawnColor = row.color;
                drawn = true;
            }
            check.setOnCheckedChangeListener(null);
            check.setChecked(row.checked);
            check.jumpDrawablesToCurrentState();
            check.setContentDescription(row.title);
            check.setOnCheckedChangeListener(
                    (button, checked) -> listener.onToggle(row.calendarId, checked));
            itemView.setOnClickListener(v -> check.toggle());
        }
    }

    /**
     * La casilla de un calendario: cuadrado redondeado relleno de su color con la marca (se ve) o
     * solo su borde (oculto). La marca va en tinta oscura o clara segun la luminancia del color.
     */
    static Drawable checkDrawable(Context ctx, int calendarColor) {
        Resources r = ctx.getResources();
        int size = r.getDimensionPixelSize(R.dimen.calendar_device_check_size);
        float radius = r.getDimension(R.dimen.calendar_device_check_radius);
        int stroke = r.getDimensionPixelSize(R.dimen.calendar_device_check_stroke);
        int inset = r.getDimensionPixelSize(R.dimen.calendar_device_check_glyph_inset);
        // Los colores del proveedor pueden traer alfa 0: siempre opacos.
        int color = ColorUtils.setAlphaComponent(calendarColor, 255);

        GradientDrawable box = new GradientDrawable();
        box.setShape(GradientDrawable.RECTANGLE);
        box.setCornerRadius(radius);
        box.setColor(color);
        box.setSize(size, size);
        Drawable glyph = ContextCompat.getDrawable(ctx, R.drawable.ic_check_24).mutate();
        glyph.setTint(ContextCompat.getColor(ctx, ColorUtils.calculateLuminance(color) > 0.4
                ? R.color.bb_on_primary : R.color.bb_on_surface));
        LayerDrawable on = new LayerDrawable(new Drawable[]{box, glyph});
        // La marca es un vector de 24dp: sin tamaño propio agrandaba la capa y la casilla se recortaba.
        on.setLayerSize(0, size, size);
        on.setLayerSize(1, size - 2 * inset, size - 2 * inset);
        on.setLayerGravity(1, Gravity.CENTER);

        GradientDrawable off = new GradientDrawable();
        off.setShape(GradientDrawable.RECTANGLE);
        off.setCornerRadius(radius);
        off.setColor(Color.TRANSPARENT);
        off.setStroke(stroke, color);
        off.setSize(size, size);

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_checked}, on);
        states.addState(new int[]{}, off);
        return states;
    }
}
