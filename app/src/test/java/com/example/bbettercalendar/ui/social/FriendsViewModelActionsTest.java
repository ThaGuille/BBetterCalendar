package com.example.bbettercalendar.ui.social;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.MutableLiveData;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.social.SocialRepository;
import com.example.bbettercalendar.social.friends.FriendCard;
import com.example.bbettercalendar.social.friends.FriendRequest;
import com.example.bbettercalendar.social.friends.FriendsRepository;
import com.example.bbettercalendar.social.friends.ReportRepository;
import com.example.bbettercalendar.social.inbox.InboxItem;
import com.example.bbettercalendar.social.inbox.InboxRepository;
import com.example.bbettercalendar.social.profile.ProfileRepository;
import com.example.bbettercalendar.social.push.FriendsNotificationsCleaner;
import com.example.bbettercalendar.social.stats.RankingRepository;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

/** Acciones de la lista de Amigos: un segundo toque no repite la acción (U8.4) y atender limpia la campana (U5.4). */
public class FriendsViewModelActionsTest {

    private final FriendCard bob = new FriendCard("bob", "bob_h", "Bob", 1);
    private final FriendCard me = new FriendCard("me", "me_h", "Me", 2);
    private final FriendRequest request =
            new FriendRequest("bob_me", bob, me, FriendRequest.Status.PENDING, null, null);
    private final FriendsRepository friends = mock(FriendsRepository.class);
    private final InboxRepository inbox = mock(InboxRepository.class);
    private final FriendsNotificationsCleaner notifications = mock(FriendsNotificationsCleaner.class);
    private FriendsViewModel vm;

    @Before
    public void setUp() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override
            public void executeOnDiskIO(Runnable r) {
                r.run();
            }

            @Override
            public void postToMainThread(Runnable r) {
                r.run();
            }

            @Override
            public boolean isMainThread() {
                return true;
            }
        });
        when(friends.observeFriends()).thenReturn(new MutableLiveData<>());
        when(friends.observeIncoming()).thenReturn(new MutableLiveData<>());
        when(friends.observeOutgoing()).thenReturn(new MutableLiveData<>());
        RankingRepository ranking = mock(RankingRepository.class);
        when(ranking.observeRanking()).thenReturn(new MutableLiveData<>());
        ProfileRepository profiles = mock(ProfileRepository.class);
        when(profiles.observeMine()).thenReturn(new MutableLiveData<>());
        SocialRepository social = mock(SocialRepository.class);
        when(social.getSnapshot()).thenReturn(new MutableLiveData<>());
        vm = new FriendsViewModel(friends, mock(ReportRepository.class), ranking, profiles, social, inbox,
                notifications);
    }

    @After
    public void tearDown() {
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    @Test
    public void aSecondTapOnTheSameRequestIsIgnoredUntilTheFirstAnswers() {
        vm.accept(request);
        vm.accept(request);
        vm.decline(request);
        ArgumentCaptor<FriendsRepository.Callback> cb = ArgumentCaptor.forClass(FriendsRepository.Callback.class);
        verify(friends, times(1)).accept(eq(request), cb.capture());
        verify(friends, never()).decline(any(), any());

        cb.getValue().onError(new RuntimeException("net"));
        vm.accept(request);
        verify(friends, times(2)).accept(eq(request), any());
    }

    @Test
    public void answeringARequestClearsItsNotice() {
        vm.accept(request);
        ArgumentCaptor<FriendsRepository.Callback> cb = ArgumentCaptor.forClass(FriendsRepository.Callback.class);
        verify(friends).accept(eq(request), cb.capture());
        verify(inbox, never()).markRead(any());

        cb.getValue().onSuccess();
        verify(inbox).markRead(InboxItem.requestId("bob"));
        verify(notifications).cancel(InboxItem.requestId("bob"));
        assertEquals(R.string.friends_toast_accepted, vm.getEvent().getValue().message);
    }
}
