package com.example.demo.controller;

import com.example.demo.model.Message;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.TeamMember;
import com.example.demo.model.User;
import com.example.demo.repository.MessageRepository;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.TeamMemberRepository;
import com.example.demo.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MessageControllerTest {
    private final MessageRepository messages = mock(MessageRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ProjectMemberRepository projects = mock(ProjectMemberRepository.class);
    private final TeamMemberRepository teams = mock(TeamMemberRepository.class);
    private final OAuth2User principal = mock(OAuth2User.class);
    private final MessageController controller = new MessageController(messages, users, projects, teams);

    private void signedInAs(String login) {
        User user = new User();
        user.setLogin(login);
        when(principal.getAttribute("appUserId")).thenReturn(1L);
        when(users.findById(1L)).thenReturn(Optional.of(user));
    }

    @Test
    void sendsAndReadsConversationUsingRegisteredLoginCasing() {
        signedInAs("sender");
        User recipient = new User();
        recipient.setLogin("Alice");
        when(users.findByLoginIgnoreCase("alice")).thenReturn(Optional.of(recipient));
        TeamMember senderTeam = new TeamMember();
        senderTeam.setTeamId(10L);
        TeamMember recipientTeam = new TeamMember();
        recipientTeam.setTeamId(10L);
        when(teams.findByLoginIgnoreCase("sender")).thenReturn(List.of(senderTeam));
        when(teams.findByLoginIgnoreCase("Alice")).thenReturn(List.of(recipientTeam));
        when(messages.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Message message = controller.send(principal, new MessageController.SendRequest(" alice ", null, "hello"));
        assertEquals("Alice", message.getRecipientLogin());
        controller.conversation(principal, "alice");
        verify(messages).findBySenderLoginAndRecipientLoginOrSenderLoginAndRecipientLoginOrderByCreatedAtAsc(
                "sender", "Alice", "Alice", "sender");
        OAuth2User recipientPrincipal = mock(OAuth2User.class);
        when(recipientPrincipal.getAttribute("appUserId")).thenReturn(2L);
        when(users.findById(2L)).thenReturn(Optional.of(recipient));
        when(messages.findByRecipientLoginIgnoreCaseOrderByCreatedAtDesc("Alice")).thenReturn(List.of(message));
        assertEquals(List.of(message), controller.inbox(recipientPrincipal));
        when(messages.findById(3L)).thenReturn(Optional.of(message));
        assertNotNull(controller.markRead(recipientPrincipal, 3L).getReadAt());
    }

    @Test
    void allowsSharedProjectButRejectsUnrelatedRecipients() {
        signedInAs("sender");
        User recipient = new User();
        recipient.setLogin("Alice");
        when(users.findByLoginIgnoreCase("alice")).thenReturn(Optional.of(recipient));
        when(messages.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> controller.send(principal, new MessageController.SendRequest("alice", null, "hello"))).getStatusCode());
        verify(messages, never()).save(any());

        ProjectMember senderProject = new ProjectMember();
        senderProject.setProjectId(20L);
        ProjectMember recipientProject = new ProjectMember();
        recipientProject.setProjectId(20L);
        when(projects.findByLoginIgnoreCase("sender")).thenReturn(List.of(senderProject));
        when(projects.findByLoginIgnoreCase("Alice")).thenReturn(List.of(recipientProject));
        assertEquals("Alice", controller.send(principal,
                new MessageController.SendRequest("alice", null, "hello")).getRecipientLogin());
    }

    @Test
    void listsOnlySharedMembersAndMarksUnregisteredContacts() {
        signedInAs("Me");
        TeamMember self = new TeamMember();
        self.setTeamId(10L);
        TeamMember aliceTeam = new TeamMember();
        aliceTeam.setLogin("alice");
        ProjectMember myProject = new ProjectMember();
        myProject.setProjectId(20L);
        ProjectMember aliceProject = new ProjectMember();
        aliceProject.setLogin("ALICE");
        ProjectMember bob = new ProjectMember();
        bob.setLogin("bob");
        User alice = new User();
        alice.setLogin("Alice");
        alice.setName("Alice Example");
        when(teams.findByLoginIgnoreCase("Me")).thenReturn(List.of(self));
        when(projects.findByLoginIgnoreCase("Me")).thenReturn(List.of(myProject));
        when(teams.findByTeamIdIn(List.of(10L))).thenReturn(List.of(aliceTeam));
        when(projects.findByProjectIdIn(List.of(20L))).thenReturn(List.of(aliceProject, bob));
        when(users.findByLoginIgnoreCase("alice")).thenReturn(Optional.of(alice));
        assertEquals(List.of(new MessageController.Contact("Alice", "Alice Example", true),
                new MessageController.Contact("bob", null, false)), controller.contacts(principal));
        verify(teams).findByTeamIdIn(List.of(10L));
        verify(projects).findByProjectIdIn(List.of(20L));
    }

    @Test
    void allowsRecipientCaseDifferencesButRejectsOtherReaders() {
        signedInAs("Alice");
        Message message = new Message();
        message.setRecipientLogin("alice");
        when(messages.findById(3L)).thenReturn(Optional.of(message));
        assertNotNull(controller.markRead(principal, 3L).getReadAt());
        message.setRecipientLogin("bob");
        assertThrows(ResponseStatusException.class, () -> controller.markRead(principal, 3L));
    }
}
