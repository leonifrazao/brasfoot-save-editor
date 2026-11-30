package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Paths;

/** Runs on the attach JDK, which may be older than the editor's JVM. */
public final class AttachLauncher {
    private AttachLauncher() {}

    public static void main(String[] args) throws Exception {
        Class<?> attach = Class.forName("com.sun.tools.attach.VirtualMachine");
        Object vm = attach.getMethod("attach", String.class).invoke(null, args[0]);
        try {
            attach.getMethod("loadAgent", String.class, String.class).invoke(vm, args[1], args[2]);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            // Older HotSpot versions send a bare 0, which newer attach clients report as an exception.
            // The response belongs to this request and confirms that the agent ran.
            if (!"com.sun.tools.attach.AgentLoadException".equals(cause.getClass().getName())
                    || !"0".equals(cause.getMessage())
                    || !Files.isRegularFile(Paths.get(args[2], "response.properties"))) {
                throw failure;
            }
        } finally {
            attach.getMethod("detach").invoke(vm);
        }
    }
}
