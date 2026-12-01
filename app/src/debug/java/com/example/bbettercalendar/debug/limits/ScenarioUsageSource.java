package com.example.bbettercalendar.debug.limits;

import com.example.bbettercalendar.usage.UsageSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fuente de uso falsa de un escenario: por ambito, intervalos de primer plano fijos. La respuesta es
 * el solapamiento de esos intervalos con [from, to).
 */
final class ScenarioUsageSource implements UsageSource {
    private final Map<String, List<long[]>> intervals = new HashMap<>();

    void add(String scope, long fromMillis, long toMillis) {
        if (toMillis <= fromMillis) return;
        List<long[]> list = intervals.get(scope);
        if (list == null) {
            list = new ArrayList<>();
            intervals.put(scope, list);
        }
        list.add(new long[]{fromMillis, toMillis});
    }

    @Override
    public long foregroundMillis(String scope, long fromMillis, long toMillis) {
        List<long[]> list = intervals.get(scope);
        if (list == null) return 0L;
        long sum = 0L;
        for (long[] i : list) {
            long a = Math.max(i[0], fromMillis);
            long b = Math.min(i[1], toMillis);
            if (b > a) sum += b - a;
        }
        return sum;
    }
}
