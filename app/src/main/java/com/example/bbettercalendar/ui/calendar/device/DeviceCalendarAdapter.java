package com.example.bbettercalendar.ui.calendar.device;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bbettercalendar.R;

/** Cabeceras de cuenta y filas de calendario (punto de color, nombre y casilla) de la hoja. */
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
        final View dot;
        final TextView name;
        final CheckBox check;

        CalendarHolder(View v) {
            super(v);
            dot = v.findViewById(R.id.deviceCalendarDot);
            name = v.findViewById(R.id.deviceCalendarName);
            check = v.findViewById(R.id.deviceCalendarCheck);
        }

        void bind(DeviceCalendarRow row, OnToggle listener) {
            name.setText(row.title);
            ViewCompat.setBackgroundTintList(dot, ColorStateList.valueOf(row.color));
            check.setOnCheckedChangeListener(null);
            check.setChecked(row.checked);
            check.setContentDescription(row.title);
            check.setOnCheckedChangeListener(
                    (button, checked) -> listener.onToggle(row.calendarId, checked));
            itemView.setOnClickListener(v -> check.toggle());
        }
    }
}
