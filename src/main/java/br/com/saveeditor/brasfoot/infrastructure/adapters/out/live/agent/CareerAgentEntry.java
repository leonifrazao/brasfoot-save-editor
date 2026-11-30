package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent;

import java.lang.instrument.Instrumentation;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Paths;

/** Loads each request from its own agent JAR, even if an earlier editor version already attached. */
public final class CareerAgentEntry {
    private CareerAgentEntry() {}

    public static void agentmain(String directory, Instrumentation instrumentation) throws Exception {
        URL jar = Paths.get(directory).resolve("agent.jar").toUri().toURL();
        try (URLClassLoader requestLoader = new URLClassLoader(new URL[]{jar}, null)) {
            Class<?> agent = Class.forName(
                    "br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent.LiveEditorAgent",
                    true, requestLoader);
            agent.getMethod("agentmain", String.class, Instrumentation.class)
                    .invoke(null, directory, instrumentation);
        }
    }
}
