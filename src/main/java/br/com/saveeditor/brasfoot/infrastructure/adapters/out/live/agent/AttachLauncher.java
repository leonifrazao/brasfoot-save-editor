package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent;

/** Runs on the attach JDK, which may be older than the editor's JVM. */
public final class AttachLauncher {
    private AttachLauncher() {}

    public static void main(String[] args) throws Exception {
        Class<?> attach = Class.forName("com.sun.tools.attach.VirtualMachine");
        Object vm = attach.getMethod("attach", String.class).invoke(null, args[0]);
        try {
            attach.getMethod("loadAgent", String.class, String.class).invoke(vm, args[1], args[2]);
        } finally {
            attach.getMethod("detach").invoke(vm);
        }
    }
}
