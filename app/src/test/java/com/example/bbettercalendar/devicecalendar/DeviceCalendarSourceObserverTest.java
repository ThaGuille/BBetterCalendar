package com.example.bbettercalendar.devicecalendar;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;

import org.junit.Before;
import org.junit.Test;

/**
 * Registro del ContentObserver de {@link DeviceCalendarSource}: un registro que falla (sin permiso)
 * no deja el observer dado por registrado, y el siguiente addChangeListener lo intenta otra vez.
 */
public class DeviceCalendarSourceObserverTest {

    private ContentResolver resolver;
    private ContentObserver created;
    private DeviceCalendarSource source;

    @Before
    public void setUp() {
        Context context = mock(Context.class);
        resolver = mock(ContentResolver.class);
        when(context.getContentResolver()).thenReturn(resolver);
        source = new DeviceCalendarSource(context) {
            @Override
            ContentObserver createObserver() {
                created = mock(ContentObserver.class);
                return created;
            }
        };
    }

    @Test
    public void aRegistrationThatThrewIsRetriedByTheNextListener() {
        doThrow(new SecurityException("no permission")).doNothing().when(resolver)
                .registerContentObserver(any(), anyBoolean(), any(ContentObserver.class));

        source.addChangeListener(() -> { });
        // el permiso se concede: otro oyente vuelve a registrar
        source.addChangeListener(() -> { });

        verify(resolver, times(2)).registerContentObserver(any(), eq(true),
                any(ContentObserver.class));
    }

    @Test
    public void removingNeverUnregistersAnObserverThatWasNotRegistered() {
        Runnable a = () -> { };
        doThrow(new SecurityException("no permission")).when(resolver)
                .registerContentObserver(any(), anyBoolean(), any(ContentObserver.class));
        source.addChangeListener(a);
        source.removeChangeListener(a);
        verify(resolver, never()).unregisterContentObserver(any(ContentObserver.class));
    }

    @Test
    public void removingTheLastListenerUnregistersTheObserverThatWasRegistered() {
        Runnable a = () -> { };
        source.addChangeListener(a);
        ContentObserver registered = created;
        source.removeChangeListener(a);
        verify(resolver).unregisterContentObserver(registered);
    }
}
