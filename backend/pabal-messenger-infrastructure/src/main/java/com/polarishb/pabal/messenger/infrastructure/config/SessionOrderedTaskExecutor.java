package com.polarishb.pabal.messenger.infrastructure.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.support.MessageHandlingRunnable;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 같은 연결에서 온 STOMP 명령을 받은 순서대로 하나씩 처리한다. 다른 연결의 명령은 기다리지 않는다.
 * <p>
 * Spring의 {@code setPreserveReceiveOrder}도 순서를 지키지만, 인증이나 인가에서 거부한 명령의 예외를 삼켜
 * client가 {@code ERROR} frame을 받지 못하므로 쓰지 않는다.
 */
final class SessionOrderedTaskExecutor extends ThreadPoolTaskExecutor {

    private static final Logger log = LoggerFactory.getLogger(SessionOrderedTaskExecutor.class);

    /** 처리 중인 session만 들어 있다. 값은 앞의 명령이 끝나기를 기다리는 작업이다. */
    private final Map<String, Queue<Runnable>> waitingTasks = new ConcurrentHashMap<>();

    @Override
    public void execute(Runnable task) {
        String sessionId = sessionId(task);

        if (sessionId == null) {
            super.execute(task);
            return;
        }
        if (waitBehindRunningTask(sessionId, task)) {
            return;
        }

        try {
            super.execute(() -> runInOrder(sessionId, task));
        } catch (RejectedExecutionException ex) {
            // 종료 중이면 channel도 작업을 호출한 thread에서 실행한다.
            runInOrder(sessionId, task);
        }
    }

    private static String sessionId(Runnable task) {
        return task instanceof MessageHandlingRunnable messageTask
                ? SimpMessageHeaderAccessor.getSessionId(messageTask.getMessage().getHeaders())
                : null;
    }

    private boolean waitBehindRunningTask(String sessionId, Runnable task) {
        AtomicBoolean waiting = new AtomicBoolean();
        waitingTasks.compute(sessionId, (id, tasks) -> {
            if (tasks == null) {
                return new ArrayDeque<>();
            }
            waiting.set(tasks.add(task));
            return tasks;
        });
        return waiting.get();
    }

    private void runInOrder(String sessionId, Runnable firstTask) {
        for (Runnable task = firstTask; task != null; task = nextTask(sessionId)) {
            try {
                task.run();
            } catch (RuntimeException ex) {
                log.error("Failed to handle STOMP message: sessionId={}", sessionId, ex);
            }
        }
    }

    private Runnable nextTask(String sessionId) {
        AtomicReference<Runnable> next = new AtomicReference<>();
        waitingTasks.computeIfPresent(sessionId, (id, tasks) -> {
            next.set(tasks.poll());
            return next.get() == null ? null : tasks;
        });
        return next.get();
    }
}
