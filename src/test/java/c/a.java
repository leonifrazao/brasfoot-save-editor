package c;

import best.f;

/** Stand-in for the game's state holder, loaded by the attach test in a separate JVM. */
public final class a {
    public static final f SR = new f();

    public static void main(String[] args) throws Exception {
        java.nio.file.Files.createFile(java.nio.file.Path.of(args[0]));
        new java.util.concurrent.CountDownLatch(1).await();
    }
}
