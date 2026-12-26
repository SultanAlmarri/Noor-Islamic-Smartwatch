package com.noor.wear;

import com.google.android.gms.wearable.DataEvent;
import com.google.android.gms.wearable.DataEventBuffer;
import java.lang.reflect.Field;
import java.util.Iterator;
import java.util.List;

/**
 * What has arrived from the phone, for a test of the listener. (Made without the library's constructor: its DataHolder is a
 * class the PC's Java refuses to load. In Java, as Kotlin takes the library's class for an abstract one.)
 */
final class ArrivedEvents extends DataEventBuffer {
    private List<DataEvent> events;

    private ArrivedEvents() { super(null); }

    static DataEventBuffer of(List<DataEvent> events) throws Exception {
        Class<?> unsafe = Class.forName("sun.misc.Unsafe");
        Field f = unsafe.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        ArrivedEvents a = (ArrivedEvents) unsafe.getMethod("allocateInstance", Class.class).invoke(f.get(null), ArrivedEvents.class);
        a.events = events;
        return a;
    }

    @Override public int getCount() { return events.size(); }
    @Override public Iterator<DataEvent> iterator() { return events.iterator(); }
}
