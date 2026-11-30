package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent;

import javax.swing.Timer;
import javax.swing.UIManager;
import java.awt.Frame;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;

final class LiveOverallFreeze {
    private static final String KEY = LiveOverallFreeze.class.getName();
    private static final int PERIOD_MS = 125;

    private LiveOverallFreeze() {}

    static int set(Field activeCareer, Object career, Object player, Field overall, boolean frozen)
            throws IllegalAccessException {
        Object[] state = state(career);
        int value = overall.getInt(player);
        if (frozen) {
            if (state == null) state = start(activeCareer, career);
            locks(state).putIfAbsent(player, new Object[]{overall, value});
            return (Integer) locks(state).get(player)[1];
        }
        if (state != null) {
            locks(state).remove(player);
            if (locks(state).isEmpty()) stop(state);
        }
        return value;
    }

    static void updateIfFrozen(Object career, Object player, int value) {
        Object[] state = state(career);
        if (state == null) return;
        Object[] lock = locks(state).get(player);
        if (lock != null) lock[1] = value;
    }

    private static Object[] start(Field activeCareer, Object career) {
        // Each attach uses a fresh classloader. Share only JDK types in the game's Swing context.
        Object[] state = new Object[]{new WeakReference<>(career), new IdentityHashMap<>(), null};
        Timer timer = new Timer(PERIOD_MS, event -> restore(activeCareer, state));
        state[2] = timer;
        UIManager.put(KEY, state);
        timer.start();
        return state;
    }

    private static void restore(Field activeCareer, Object[] state) {
        try {
            Object career = ((WeakReference<?>) state[0]).get();
            if (career == null || activeCareer.get(null) != career) {
                stop(state);
                return;
            }
            boolean changed = false;
            for (Map.Entry<Object, Object[]> lock : locks(state).entrySet()) {
                Object player = lock.getKey();
                Field overall = (Field) lock.getValue()[0];
                int value = (Integer) lock.getValue()[1];
                if (overall.getInt(player) != value) {
                    overall.setInt(player, value);
                    changed = true;
                }
            }
            if (changed) for (Frame frame : Frame.getFrames()) if (frame.isShowing()) frame.repaint();
        } catch (ReflectiveOperationException | RuntimeException incompatibleCareer) {
            stop(state);
        }
    }

    private static Object[] state(Object career) {
        Object value = UIManager.get(KEY);
        if (!(value instanceof Object[])) return null;
        Object[] state = (Object[]) value;
        if (((WeakReference<?>) state[0]).get() == career) return state;
        stop(state);
        return null;
    }

    private static void stop(Object[] state) {
        ((Timer) state[2]).stop();
        locks(state).clear();
        if (UIManager.get(KEY) == state) UIManager.getDefaults().remove(KEY);
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object[]> locks(Object[] state) {
        return (Map<Object, Object[]>) state[1];
    }
}
