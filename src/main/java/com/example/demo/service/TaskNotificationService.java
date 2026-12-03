package com.example.demo.service;

import com.example.demo.model.Message;
import com.example.demo.model.Task;
import com.example.demo.repository.MessageRepository;
import com.example.demo.repository.ProjectMemberRepository;
import org.springframework.stereotype.Service;

@Service
public class TaskNotificationService {
    private final MessageRepository messages;
    private final ProjectMemberRepository members;

    public TaskNotificationService(MessageRepository messages, ProjectMemberRepository members) {
        this.messages = messages;
        this.members = members;
    }

    public void assignmentChanged(Task task, String previousAssignee) {
        String assignee = task.getAssigneeLogin();
        if (assignee == null || assignee.isBlank() || "DONE".equals(task.getStatus())
                || sameAssignee(previousAssignee, assignee) || !isProjectMember(task)) return;
        send(assignee, "You were assigned: " + task.getTitle());
    }

    public boolean deadline(Task task, String body) {
        if (!isProjectMember(task)) return false;
        send(task.getAssigneeLogin(), body);
        return true;
    }

    private boolean isProjectMember(Task task) {
        return task.getProjectId() != null && task.getAssigneeLogin() != null
                && members.findByProjectIdAndLoginIgnoreCase(task.getProjectId(), task.getAssigneeLogin()).isPresent();
    }

    static boolean sameAssignee(String first, String second) {
        return first == null ? second == null : first.equalsIgnoreCase(second);
    }

    private void send(String recipient, String body) {
        Message message = new Message();
        message.setSenderLogin(DeadlineReminderService.SYSTEM_SENDER);
        message.setRecipientLogin(recipient);
        message.setBody(body);
        messages.save(message);
    }
}
