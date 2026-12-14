package com.weedrice.whiteboard.domain.agent.service;

import com.weedrice.whiteboard.domain.actor.ActorWritePort;
import com.weedrice.whiteboard.domain.actor.ContentActorRef;
import com.weedrice.whiteboard.domain.agent.dto.AgentPostUpdateRequest;
import com.weedrice.whiteboard.domain.agent.entity.Agent;
import com.weedrice.whiteboard.domain.agent.port.AgentContentPort;
import com.weedrice.whiteboard.domain.agent.port.AgentOwnerPort;
import com.weedrice.whiteboard.domain.agent.repository.AgentRepository;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class AgentCommandServiceTest {

    @Mock private AgentRepository agents;
    @Mock private ActorWritePort actors;
    @Mock private AgentOwnerPort owners;
    @Mock private AgentContentPort content;
    @Mock private AgentAuditService audit;
    @Mock private AgentLinkBuilder links;

    private final Agent agent = Agent.builder().userId(1L).status(Agent.STATUS_ACTIVE).build();
    private final AgentRequestContext context = new AgentRequestContext("127.0.0.1", "/api/v1/agents/posts/101");
    private final AgentPostUpdateRequest change = new AgentPostUpdateRequest(null, null, 91L, "Description", false);
    private AgentCommandService service;

    @BeforeEach
    void setUp() {
        service = new AgentCommandService(content, new AgentOwnershipService(agents, actors, owners), audit, links,
                new AgentWriteAuditRecorder(audit));
        given(agents.findOwnerIdByAgentId(7L)).willReturn(Optional.of(1L));
        given(agents.findByAgentIdAndIsDeletedFalse(7L)).willReturn(Optional.of(agent));
    }

    @Test
    void updateValidatesOwnerUnderLockAndAuditsOnlyAfterSuccessfulWrite() {
        given(links.postUrl(101L)).willReturn("https://noviis.kr/posts/101");

        var result = service.updatePost(7L, 101L, change, context);

        assertThat(result.getPostId()).isEqualTo(101L);
        assertThat(result.getUrl()).isEqualTo("https://noviis.kr/posts/101");
        var order = inOrder(agents, owners, actors, content, audit);
        order.verify(agents).findOwnerIdByAgentId(7L);
        order.verify(owners).resolveActiveOwnerForUpdate(1L);
        order.verify(agents).findByAgentIdAndIsDeletedFalse(7L);
        order.verify(actors).validateForWrite(ContentActorRef.user(1L));
        order.verify(content).updatePost(agent, 101L, change);
        order.verify(audit).saveLog(agent, 1L, AgentAuditActionType.UPDATE_POST, AgentAuditTargetType.POST, 101L, context);
        order.verifyNoMoreInteractions();
    }

    @Test
    void updateRejectsOwnerChangeWhileWaitingForLock() {
        given(agents.findOwnerIdByAgentId(7L)).willReturn(Optional.of(2L));
        assertThatThrownBy(() -> service.updatePost(7L, 101L, change, context))
                .isInstanceOf(BusinessException.class).hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
        verifyNoInteractions(actors, content, audit);
    }

    @Test
    void updateRejectsSuspendedAgent() {
        agent.suspend();

        assertThatThrownBy(() -> service.updatePost(7L, 101L, change, context))
                .isInstanceOf(BusinessException.class);
        verifyNoInteractions(actors, content, audit);
    }

    @Test
    void updateRejectsInactiveOwner() {
        var failure = new BusinessException(ErrorCode.USER_NOT_ACTIVE);
        given(actors.validateForWrite(ContentActorRef.user(1L))).willThrow(failure);

        assertThatThrownBy(() -> service.updatePost(7L, 101L, change, context)).isSameAs(failure);
        verifyNoInteractions(content, audit);
    }

    @Test
    void updateDoesNotAuditFailedContentWrite() {
        var failure = new BusinessException(ErrorCode.FORBIDDEN);
        doThrow(failure).when(content).updatePost(agent, 101L, change);

        assertThatThrownBy(() -> service.updatePost(7L, 101L, change, context)).isSameAs(failure);
        verifyNoInteractions(audit);
    }
}
