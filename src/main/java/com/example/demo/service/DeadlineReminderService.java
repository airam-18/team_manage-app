package com.example.demo.service;

import com.example.demo.model.Message;
import com.example.demo.model.Task;
import com.example.demo.repository.MessageRepository;
import com.example.demo.repository.TaskRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/** Sends at most one reminder per task per day for tasks that are overdue or due within a day. */
@Service
public class DeadlineReminderService {

    public static final String SYSTEM_SENDER = "system";

    private final TaskRepository tasks;
    private final MessageRepository messages;

    public DeadlineReminderService(TaskRepository tasks, MessageRepository messages) {
        this.tasks = tasks;
        this.messages = messages;
    }

    @Scheduled(cron = "${app.reminders.cron:0 0 8 * * *}")
    public int sendReminders() {
        LocalDate today = LocalDate.now();
        int sent = 0;
        for (Task t : tasks.findByDeadlineLessThanEqualAndStatusNotAndAssigneeLoginIsNotNull(today.plusDays(1), "DONE")) {
            if (today.equals(t.getLastReminderOn())) continue;
            boolean overdue = t.getDeadline().isBefore(today);
            Message m = new Message();
            m.setSenderLogin(SYSTEM_SENDER);
            m.setRecipientLogin(t.getAssigneeLogin());
            m.setBody((overdue ? "Overdue: " : "Due " + (t.getDeadline().equals(today) ? "today: " : "tomorrow: "))
                    + t.getTitle() + " (deadline " + t.getDeadline() + ")");
            messages.save(m);
            t.setLastReminderOn(today);
            tasks.save(t);
            sent++;
        }
        return sent;
    }
}
