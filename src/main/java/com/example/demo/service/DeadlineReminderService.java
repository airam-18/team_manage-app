package com.example.demo.service;

import com.example.demo.model.Task;
import com.example.demo.repository.TaskRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Locale;

/** Sends a reminder when an assigned task enters the due-soon or overdue window. */
@Service
public class DeadlineReminderService {

    public static final String SYSTEM_SENDER = "system";

    private final TaskRepository tasks;
    private final TaskNotificationService notifications;

    public DeadlineReminderService(TaskRepository tasks, TaskNotificationService notifications) {
        this.tasks = tasks;
        this.notifications = notifications;
    }

    @Scheduled(cron = "${app.reminders.cron:0 */15 * * * *}")
    @Transactional
    public int sendReminders() {
        LocalDate today = LocalDate.now();
        int sent = 0;
        for (Task t : tasks.findByDeadlineLessThanEqualAndStatusNotAndAssigneeLoginIsNotNull(today.plusDays(7), "DONE")) {
            if (t.getAssigneeLogin().isBlank()) continue;
            boolean overdue = t.getDeadline().isBefore(today);
            String key = t.getDeadline() + "|" + t.getAssigneeLogin().toLowerCase(Locale.ROOT) + "|" + (overdue ? "OVERDUE" : "SOON");
            if (key.equals(t.getLastDeadlineNotice())) continue;
            if (!notifications.deadline(t, (overdue ? "Overdue: " : "Due soon: ")
                    + t.getTitle() + " (deadline " + t.getDeadline() + ")")) continue;
            t.setLastDeadlineNotice(key);
            t.setLastReminderOn(today);
            tasks.save(t);
            sent++;
        }
        return sent;
    }
}
