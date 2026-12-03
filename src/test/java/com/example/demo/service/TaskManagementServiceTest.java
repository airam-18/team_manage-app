package com.example.demo.service;

import com.example.demo.model.ProjectMember;
import com.example.demo.model.Task;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.rmi.TaskData;
import com.example.demo.rmi.TaskOperationException;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TaskManagementServiceTest {
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final ProjectMemberRepository members = mock(ProjectMemberRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final ActivityService activity = mock(ActivityService.class);
    private final TaskNotificationService notifications = mock(TaskNotificationService.class);
    private final TaskManagementService service = new TaskManagementService(projects, members, tasks, activity, notifications);

    @Test
    void createsAssignedTaskAndRecordsActivity() throws Exception {
        when(projects.existsById(3L)).thenReturn(true);
        when(members.findByProjectIdAndLoginIgnoreCase(3L, "alice")).thenReturn(Optional.of(new ProjectMember()));
        when(tasks.save(any(Task.class))).thenAnswer(invocation -> {
            Task task = invocation.getArgument(0);
            task.setId(42L);
            return task;
        });
        TaskData result = service.create(3L, "  Ship feature  ", "alice", LocalDate.of(2030, 1, 1), "alice");
        assertEquals("Ship feature", result.title());
        assertEquals("TODO", result.status());
        assertEquals("TASK", result.kind());
        assertEquals("MEDIUM", result.priority());
        assertEquals("alice", result.assigneeLogin());
        verify(activity).record(3L, 42L, "alice", "TASK_CREATED", "Created task Ship feature");
        verify(notifications).assignmentChanged(any(Task.class), isNull());
    }

    @Test
    void validatesPriorityAndPreservesItForOlderEdits() throws Exception {
        when(projects.existsById(3L)).thenReturn(true);
        when(tasks.save(any(Task.class))).thenAnswer(invocation -> invocation.getArgument(0));
        TaskData created = service.createWithPriority(3L, "Task", null, null, "HIGH", "alice");
        assertEquals("HIGH", created.priority());
        assertThrows(TaskOperationException.class, () -> service.createWithPriority(3L, "Task", null, null, "URGENT", "alice"));
        Task existing = new Task();
        existing.setProjectId(3L);
        existing.setKind("TASK");
        existing.setTitle("Task");
        existing.setPriority("HIGH");
        when(tasks.findById(42L)).thenReturn(Optional.of(existing));
        assertEquals("HIGH", service.edit(3L, 42L, "Renamed", null, null, "alice").priority());
        assertEquals("LOW", service.editWithPriority(3L, 42L, "Renamed", null, null, "LOW", "alice").priority());
        assertThrows(TaskOperationException.class, () -> service.editWithPriority(3L, 42L, "Renamed", null, null, "INVALID", "alice"));
        assertEquals("LOW", existing.getPriority());
    }

    @Test
    void rejectsInvalidInputAndCrossProjectUpdates() throws Exception {
        when(projects.existsById(3L)).thenReturn(true);
        assertThrows(TaskOperationException.class, () -> service.create(3L, " ", null, null, "alice"));
        assertThrows(TaskOperationException.class, () -> service.create(3L, "Task", "outsider", null, "alice"));
        Task task = new Task();
        task.setProjectId(4L);
        task.setKind("TASK");
        when(tasks.findById(42L)).thenReturn(Optional.of(task));
        assertEquals(TaskOperationException.Reason.NOT_FOUND,
                assertThrows(TaskOperationException.class, () -> service.updateStatus(3L, 42L, "DONE", "alice")).getReason());
        task.setProjectId(3L);
        assertThrows(TaskOperationException.class, () -> service.updateStatus(3L, 42L, "INVALID", "alice"));
        task.setKind("ISSUE");
        assertThrows(TaskOperationException.class, () -> service.updateStatus(3L, 42L, "DONE", "alice"));
        verify(tasks, never()).save(any(Task.class));
        verifyNoInteractions(activity);
    }

    @Test
    void updatesStatusAndDoesNotDuplicateActivityForNoChange() throws Exception {
        when(projects.existsById(3L)).thenReturn(true);
        Task task = new Task();
        task.setId(42L);
        task.setProjectId(3L);
        task.setTitle("Fix bug");
        task.setKind("TASK");
        task.setStatus("TODO");
        when(tasks.findById(42L)).thenReturn(Optional.of(task));
        assertEquals("DONE", service.updateStatus(3L, 42L, "DONE", "alice").status());
        service.updateStatus(3L, 42L, "DONE", "alice");
        verify(tasks, times(1)).save(task);
        verify(activity, times(1)).record(3L, 42L, "alice", "TASK_STATUS_CHANGED", "Changed Fix bug to DONE");
    }

    @Test
    void editsTaskDetailsAndValidatesAssignee() throws Exception {
        when(projects.existsById(3L)).thenReturn(true);
        Task task = new Task();
        task.setId(42L);
        task.setProjectId(3L);
        task.setTitle("Old title");
        task.setKind("TASK");
        task.setStatus("TODO");
        when(tasks.findById(42L)).thenReturn(Optional.of(task));
        when(members.findByProjectIdAndLoginIgnoreCase(3L, "alice")).thenReturn(Optional.of(new ProjectMember()));
        TaskData result = service.edit(3L, 42L, " New title ", "alice", LocalDate.of(2030, 1, 1), "alice");
        assertEquals("New title", result.title());
        assertEquals("alice", result.assigneeLogin());
        assertEquals(LocalDate.of(2030, 1, 1), result.deadline());
        verify(notifications).assignmentChanged(task, null);
        verify(activity).record(3L, 42L, "alice", "TASK_UPDATED", "Updated task New title");
        assertThrows(TaskOperationException.class, () -> service.edit(3L, 42L, "Name", "outsider", null, "alice"));
    }
}
