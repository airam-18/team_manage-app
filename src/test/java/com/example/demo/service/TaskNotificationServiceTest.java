package com.example.demo.service;

import com.example.demo.model.Message;
import com.example.demo.model.Task;
import com.example.demo.repository.MessageRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.model.ProjectMember;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TaskNotificationServiceTest {
    @Test
    void createsAssignmentAlertsOnlyForNewAssignees() {
        MessageRepository messages = mock(MessageRepository.class);
        ProjectMemberRepository members = mock(ProjectMemberRepository.class);
        TaskNotificationService service = new TaskNotificationService(messages, members);
        Task task = new Task();
        task.setProjectId(1L);
        when(members.findByProjectIdAndLoginIgnoreCase(1L, "Alice")).thenReturn(Optional.of(new ProjectMember()));
        task.setTitle("Fix login");
        task.setAssigneeLogin("Alice");
        task.setStatus("TODO");
        service.assignmentChanged(task, null);
        service.assignmentChanged(task, "alice");
        task.setAssigneeLogin("outsider");
        service.assignmentChanged(task, "alice");
        assertFalse(service.deadline(task, "Deadline"));
        task.setAssigneeLogin("Alice");
        task.setStatus("DONE");
        service.assignmentChanged(task, "bob");
        task.setStatus("TODO");
        task.setAssigneeLogin(null);
        service.assignmentChanged(task, "Alice");

        ArgumentCaptor<Message> captured = ArgumentCaptor.forClass(Message.class);
        verify(messages, times(1)).save(captured.capture());
        assertEquals("system", captured.getValue().getSenderLogin());
        assertEquals("Alice", captured.getValue().getRecipientLogin());
        assertEquals("You were assigned: Fix login", captured.getValue().getBody());
        assertNull(captured.getValue().getReadAt());
    }

    @Test
    void deadlineNotificationsAreSavedOncePerWindowAndAssignee() {
        TaskRepository tasks = mock(TaskRepository.class);
        TaskNotificationService notifications = mock(TaskNotificationService.class);
        DeadlineReminderService reminders = new DeadlineReminderService(tasks, notifications);
        Task task = new Task();
        task.setTitle("Ship");
        task.setAssigneeLogin("Alice");
        task.setDeadline(LocalDate.now().plusDays(7));
        when(tasks.findByDeadlineLessThanEqualAndStatusNotAndAssigneeLoginIsNotNull(any(), eq("DONE")))
                .thenReturn(List.of(task));
        when(notifications.deadline(eq(task), anyString())).thenReturn(true);

        assertEquals(1, reminders.sendReminders());
        assertEquals(0, reminders.sendReminders());
        verify(notifications, times(1)).deadline(eq(task), startsWith("Due soon:"));
        task.setAssigneeLogin("alice");
        assertEquals(0, reminders.sendReminders());
        task.setAssigneeLogin("bob");
        assertEquals(1, reminders.sendReminders());
        task.setDeadline(LocalDate.now().minusDays(1));
        assertEquals(1, reminders.sendReminders());
        assertEquals(0, reminders.sendReminders());
        verify(notifications, times(1)).deadline(eq(task), startsWith("Overdue:"));
    }
}
