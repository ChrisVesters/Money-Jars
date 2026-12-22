package com.cvesters.moneyjars.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.cvesters.moneyjars.common.exceptions.MissingEntityException;
import com.cvesters.moneyjars.jar.JarEntryService;
import com.cvesters.moneyjars.jar.JarService;
import com.cvesters.moneyjars.transaction.bdo.JarTransferTransaction;
import com.cvesters.moneyjars.transaction.bdo.JarTransferTransactionAction;

class JarTransferTransactionServiceTest {

	private final TransactionSequenceService sequenceService = mock();
	private final JarService jarService = mock();
	private final JarEntryService jarEntryService = mock();
	private final JarTransferTransactionStorageGateway storage = mock();

	private final JarTransferTransactionService service = new JarTransferTransactionService(
			sequenceService, jarService, jarEntryService, storage);

	@Nested
	class Get {

		private static final TestJarTransferTransaction TRANSACTION = TestJarTransferTransaction.CAR_SAVINGS;

		@Test
		void success() {
			final JarTransferTransaction expected = mock();
			when(storage.find(TRANSACTION.getId()))
					.thenReturn(Optional.of(expected));

			final var result = service.get(TRANSACTION.getId());

			assertThat(result).isSameAs(expected);
		}

		@Test
		void notFound() {
			when(storage.find(TRANSACTION.getId()))
					.thenReturn(Optional.empty());

			assertThatThrownBy(() -> service.get(TRANSACTION.getId()))
					.isInstanceOf(MissingEntityException.class);
		}
	}

	@Nested
	class Create {

		private static final TestJarTransferTransaction TRANSACTION = TestJarTransferTransaction.CAR_SAVINGS;

		@Test
		void success() {
			final LocalDate date = TRANSACTION.getDate();
			final BigDecimal amount = TRANSACTION.getAmount();
			final String description = TRANSACTION.getDescription();
			final long sourceJarId = TRANSACTION.getSourceJar().getId();
			final long targetJarId = TRANSACTION.getTargetJar().getId();

			final var action = new JarTransferTransactionAction.Create(date,
					amount, description, sourceJarId, targetJarId);

			when(sequenceService.getNextSequence(date)).thenReturn(4);

			final JarTransferTransaction created = mock();
			when(storage.create(argThat(transaction -> {
				assertThat(transaction.getId()).isNull();
				assertThat(transaction.getDate()).isEqualTo(date);
				assertThat(transaction.getSequence()).isEqualTo(4);
				assertThat(transaction.getAmount()).isEqualTo(amount);
				assertThat(transaction.getDescription()).isEqualTo(description);
				assertThat(transaction.getSourceJarId()).isEqualTo(sourceJarId);
				assertThat(transaction.getTargetJarId()).isEqualTo(targetJarId);
				return true;
			}))).thenReturn(created);

			when(jarService.get(sourceJarId))
					.thenReturn(TRANSACTION.getSourceJar().bdo());
			when(jarService.get(targetJarId))
					.thenReturn(TRANSACTION.getTargetJar().bdo());

			final var result = service.create(action);

			assertThat(result).isSameAs(created);
			verify(jarEntryService).create(created);
		}

		@Test
		void sourceJarNotFound() {
			final var action = createAction();
			when(jarService.get(TRANSACTION.getSourceJar().getId()))
					.thenThrow(MissingEntityException.class);

			assertThatThrownBy(() -> service.create(action))
					.isInstanceOf(MissingEntityException.class);

			verifyNoInteractions(sequenceService, storage, jarEntryService);
		}

		@Test
		void targetJarNotFound() {
			final var action = createAction();
			when(jarService.get(TRANSACTION.getSourceJar().getId()))
					.thenReturn(TRANSACTION.getSourceJar().bdo());
			when(jarService.get(TRANSACTION.getTargetJar().getId()))
					.thenThrow(MissingEntityException.class);

			assertThatThrownBy(() -> service.create(action))
					.isInstanceOf(MissingEntityException.class);

			verifyNoInteractions(sequenceService, storage, jarEntryService);
		}

		@Test
		void actionNull() {
			assertThatThrownBy(() -> service.create(null))
					.isInstanceOf(NullPointerException.class);
		}

		private static JarTransferTransactionAction.Create createAction() {
			return new JarTransferTransactionAction.Create(
					TRANSACTION.getDate(), TRANSACTION.getAmount(),
					TRANSACTION.getDescription(),
					TRANSACTION.getSourceJar().getId(),
					TRANSACTION.getTargetJar().getId());
		}
	}

	@Nested
	class Update {

		private static final TestJarTransferTransaction TRANSACTION = TestJarTransferTransaction.CAR_SAVINGS;

		@Test
		void sameDate() {
			final long id = TRANSACTION.getId();
			final LocalDate date = TRANSACTION.getDate();
			final BigDecimal amount = TRANSACTION.getAmount();
			final String description = TRANSACTION.getDescription();
			final long sourceJarId = TRANSACTION.getSourceJar().getId();
			final long targetJarId = TRANSACTION.getTargetJar().getId();

			final var action = new JarTransferTransactionAction.Update(date,
					amount, description, sourceJarId, targetJarId);

			final JarTransferTransaction existing = mock();
			when(existing.getDate()).thenReturn(date);

			final JarTransferTransaction updated = mock();
			when(storage.find(id)).thenReturn(Optional.of(existing));
			when(storage.update(existing)).thenReturn(updated);

			when(jarService.get(sourceJarId))
					.thenReturn(TRANSACTION.getSourceJar().bdo());
			when(jarService.get(targetJarId))
					.thenReturn(TRANSACTION.getTargetJar().bdo());

			final var result = service.update(id, action);

			assertThat(result).isSameAs(updated);

			final InOrder inOrder = inOrder(storage, jarEntryService, existing);
			inOrder.verify(storage).find(id);
			inOrder.verify(jarEntryService).delete(existing);
			inOrder.verify(existing).setAmount(amount);
			inOrder.verify(existing).setDescription(description);
			inOrder.verify(existing).setSourceJarId(sourceJarId);
			inOrder.verify(existing).setTargetJarId(targetJarId);
			inOrder.verify(storage).update(existing);
			inOrder.verify(jarEntryService).create(updated);

			verify(existing, never()).setDate(any());
			verify(existing, never()).setSequence(anyInt());
			verify(sequenceService, never()).getNextSequence(any());
		}

		@Test
		void newDate() {
			final long id = TRANSACTION.getId();
			final LocalDate date = TRANSACTION.getDate();
			final BigDecimal amount = TRANSACTION.getAmount();
			final String description = TRANSACTION.getDescription();
			final long sourceJarId = TRANSACTION.getSourceJar().getId();
			final long targetJarId = TRANSACTION.getTargetJar().getId();

			final var action = new JarTransferTransactionAction.Update(date,
					amount, description, sourceJarId, targetJarId);

			final JarTransferTransaction existing = mock();
			final LocalDate oldDate = LocalDate.of(2025, 12, 7);
			when(existing.getDate()).thenReturn(oldDate);

			when(sequenceService.getNextSequence(date)).thenReturn(4);

			final JarTransferTransaction updated = mock();
			when(storage.find(id)).thenReturn(Optional.of(existing));
			when(storage.update(existing)).thenReturn(updated);

			when(jarService.get(sourceJarId))
					.thenReturn(TRANSACTION.getSourceJar().bdo());
			when(jarService.get(targetJarId))
					.thenReturn(TRANSACTION.getTargetJar().bdo());

			final var result = service.update(id, action);

			assertThat(result).isSameAs(updated);

			final InOrder inOrder = inOrder(storage, jarEntryService, existing);
			inOrder.verify(storage).find(id);
			inOrder.verify(jarEntryService).delete(existing);
			inOrder.verify(existing).setDate(date);
			inOrder.verify(existing).setSequence(4);
			inOrder.verify(existing).setAmount(amount);
			inOrder.verify(existing).setDescription(description);
			inOrder.verify(existing).setSourceJarId(sourceJarId);
			inOrder.verify(existing).setTargetJarId(targetJarId);
			inOrder.verify(storage).update(existing);
			inOrder.verify(jarEntryService).create(updated);
		}

		@Test
		void sourceJarNotFound() {
			final long id = TRANSACTION.getId();
			final var action = updateAction();

			final JarTransferTransaction existing = mock();
			when(storage.find(id)).thenReturn(Optional.of(existing));
			when(jarService.get(TRANSACTION.getSourceJar().getId()))
					.thenThrow(MissingEntityException.class);

			assertThatThrownBy(() -> service.update(id, action))
					.isInstanceOf(MissingEntityException.class);

			verifyNoInteractions(sequenceService, jarEntryService);
			verify(storage, never()).update(existing);
		}

		@Test
		void targetJarNotFound() {
			final long id = TRANSACTION.getId();
			final var action = updateAction();

			final JarTransferTransaction existing = mock();
			when(storage.find(id)).thenReturn(Optional.of(existing));
			when(jarService.get(TRANSACTION.getSourceJar().getId()))
					.thenReturn(TRANSACTION.getSourceJar().bdo());
			when(jarService.get(TRANSACTION.getTargetJar().getId()))
					.thenThrow(MissingEntityException.class);

			assertThatThrownBy(() -> service.update(id, action))
					.isInstanceOf(MissingEntityException.class);

			verifyNoInteractions(sequenceService, jarEntryService);
			verify(storage, never()).update(existing);
		}

		@Test
		void actionNull() {
			final long id = TRANSACTION.getId();

			assertThatThrownBy(() -> service.update(id, null))
					.isInstanceOf(NullPointerException.class);
		}

		private static JarTransferTransactionAction.Update updateAction() {
			return new JarTransferTransactionAction.Update(
					TRANSACTION.getDate(), TRANSACTION.getAmount(),
					TRANSACTION.getDescription(),
					TRANSACTION.getSourceJar().getId(),
					TRANSACTION.getTargetJar().getId());
		}
	}

	@Nested
	class Delete {

		private static final TestJarTransferTransaction TRANSACTION = TestJarTransferTransaction.CAR_SAVINGS;

		@Test
		void success() {
			final long id = TRANSACTION.getId();

			final JarTransferTransaction existing = mock();
			when(storage.find(id)).thenReturn(Optional.of(existing));

			service.delete(id);

			final InOrder inOrder = inOrder(storage, jarEntryService);
			inOrder.verify(storage).find(id);
			inOrder.verify(jarEntryService).delete(existing);
			inOrder.verify(storage).delete(existing);
		}
	}
}
