/*
 * Copyright (c) 2027, TheHolyWaffle
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package net.runelite.client.rs.auth;

import com.google.gson.Gson;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.Mock;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.MockitoJUnitRunner;

@RunWith(MockitoJUnitRunner.Silent.class)
public class JagexAuthServiceTest
{
	@Mock
	private Client client;
	@Mock
	private ClientThread clientThread;
	@Mock
	private JagexAuthClient authClient;
	@Mock
	private SessionStore sessionStore;
	@Mock
	private ScheduledExecutorService executor;

	private JagexAuthService jagexAuthService;

	@Before
	public void before() throws IOException
	{
		doAnswer(i ->
		{
			i.getArgument(0, Runnable.class).run();
			return null;
		}).when(executor).execute(any());
		doAnswer(i ->
		{
			i.getArgument(0, Runnable.class).run();
			return null;
		}).when(clientThread).invoke(any(Runnable.class));

		when(sessionStore.load()).thenReturn(List.of(
			new Session("expired", "sub1", "expired"),
			new Session("empty", "sub2", "empty"),
			new Session("session", "sub3", "nickname")));
		when(authClient.getAccounts("expired")).thenThrow(new IOException());
		when(authClient.getAccounts("empty")).thenReturn(null);
		when(authClient.getAccounts("session")).thenReturn(new Account[]{account(1, null), account(2, "Zezima")});

		jagexAuthService = new JagexAuthService(client, clientThread, authClient, sessionStore, new Gson(), executor);
		jagexAuthService.loadFromStore().join();
	}

	@Test
	public void testSwitchToCharacter()
	{
		assertTrue(jagexAuthService.switchToCharacter(a -> a.getAccountId() == 2));
		verify(client).switchJagexAccount("session", "2", "Zezima");
	}

	@Test
	public void testSwitchToCharacterWithoutName()
	{
		assertTrue(jagexAuthService.switchToCharacter(a -> a.getAccountId() == 1));
		verify(client).switchJagexAccount("session", "1", null);
	}

	@Test
	public void testSwitchToMissingCharacter()
	{
		assertFalse(jagexAuthService.switchToCharacter(a -> a.getAccountId() == 3));
		verifyNoInteractions(client);
	}

	private static Account account(long id, String displayName)
	{
		Account account = new Account();
		account.setAccountId(id);
		account.setDisplayName(displayName);
		return account;
	}
}
