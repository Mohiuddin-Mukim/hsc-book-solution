package bd.hscsolution.student.ui;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class ExecutorServiceCompat {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    void run(Runnable runnable) {
        if (runnable != null) {
            executor.execute(runnable);
        }
    }
}