package com.unitbv.myquiz.app.tasks;

import com.unitbv.myquiz.app.services.duplicate.DuplicateDeletionTaskService;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * Configuration class for the thread pool used to read and parse the input files.
 * String Boot manages the custom thread pool. For each file we start a new thread.
 * The thread pool is used to limit the number of files processed in parallel.
 * Using CompletableFuture.supplyAsync() we can start a new thread for each method call.
 *
 * <p>Also provides {@code deleteExactDuplicatesTaskExecutor}, a small bounded pool used by
 * {@code com.unitbv.myquiz.app.services.duplicate.DuplicateDeletionTaskService} so that multiple
 * "delete exact duplicates" course requests triggered concurrently are queued and run with a
 * bounded number of worker threads instead of spawning one unmanaged {@link Thread} per request.
*/
@Configuration
@EnableConfigurationProperties(ThreadPoolTaskProperties.class)
public class ThreadPoolConfig {
    private final ThreadPoolTaskProperties properties;

    public ThreadPoolConfig(ThreadPoolTaskProperties properties) {
        this.properties = properties;
    }

    @Bean(name = "readAndParseFileTaskExecutor")
    public Executor readAndParseFileThreadPoolTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(properties.getReadAndParse().getCorePoolSize());
        executor.setMaxPoolSize(properties.getReadAndParse().getMaxPoolSize());
        executor.setThreadNamePrefix("readAndParseFileTaskExecutor-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(properties.getReadAndParse().isWaitForTasksToCompleteOnShutdown());
        executor.setAwaitTerminationSeconds(properties.getReadAndParse().getAwaitTerminationSeconds());
        executor.initialize();
        return executor;
    }

    @Bean(name = "duplicateQuestionCheckTaskExecutor")
    public Executor duplicateQuestionCheckTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(properties.getDuplicateCheck().getCorePoolSize());
        executor.setMaxPoolSize(properties.getDuplicateCheck().getMaxPoolSize());
        executor.setQueueCapacity(properties.getDuplicateCheck().getQueueCapacity());
        executor.setThreadNamePrefix("duplicateQuestionCheckTaskExecutor-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(properties.getDuplicateCheck().isWaitForTasksToCompleteOnShutdown());
        executor.setAwaitTerminationSeconds(properties.getDuplicateCheck().getAwaitTerminationSeconds());
        executor.initialize();
        return executor;
    }

    @Bean(name = "deleteExactDuplicatesTaskExecutor")
    public Executor deleteExactDuplicatesTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(properties.getDeleteExactDuplicates().getCorePoolSize());
        executor.setMaxPoolSize(properties.getDeleteExactDuplicates().getMaxPoolSize());
        executor.setQueueCapacity(properties.getDeleteExactDuplicates().getQueueCapacity());
        executor.setThreadNamePrefix("deleteExactDuplicatesTaskExecutor-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(properties.getDeleteExactDuplicates().isWaitForTasksToCompleteOnShutdown());
        executor.setAwaitTerminationSeconds(properties.getDeleteExactDuplicates().getAwaitTerminationSeconds());
        executor.initialize();
        return executor;
    }
}
