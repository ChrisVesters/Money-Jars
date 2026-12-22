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
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.cvesters.moneyjars.account.AccountEntryService;
import com.cvesters.moneyjars.account.AccountService;
import com.cvesters.moneyjars.category.CategoryService;
import com.cvesters.moneyjars.category.TestCategory;
import com.cvesters.moneyjars.common.exceptions.MissingEntityException;
import com.cvesters.moneyjars.jar.JarEntryService;
import com.cvesters.moneyjars.jar.JarService;
import com.cvesters.moneyjars.transaction.bdo.PaymentTransaction;
import com.cvesters.moneyjars.transaction.bdo.PaymentTransactionAction;
import com.cvesters.moneyjars.transaction.bdo.PaymentTransactionCategoryTotal;
import com.cvesters.moneyjars.transaction.bdo.PaymentTransactionDirection;
import com.cvesters.moneyjars.transaction.bdo.PaymentTransactionFilter;

class PaymentTransactionServiceTest {

	private final TransactionSequenceService sequenceService = mock();
	private final JarService jarService = mock();
	private final AccountService accountService = mock();
	private final CategoryService categoryService = mock();
	private final JarEntryService jarEntryService = mock();
	private final AccountEntryService accountEntryService = mock();
	private final PaymentTransactionStorageGateway storage = mock();

	private final PaymentTransactionService service = new PaymentTransactionService(
			sequenceService, jarService, accountService, categoryService,
			jarEntryService, accountEntryService, storage);

	@Nested
	class Exists {

		private static final PaymentTransactionFilter FILTER = new PaymentTransactionFilter(
				TestCategory.GROCERIES.getId());

		@Test
		void exists() {
			when(storage.exists(FILTER)).thenReturn(true);

			final boolean result = service.exists(FILTER);

			assertThat(result).isTrue();
		}

		@Test
		void notExists() {
			when(storage.exists(FILTER)).thenReturn(false);

			final boolean result = service.exists(FILTER);

			assertThat(result).isFalse();
		}

		@Test
		void filterNull() {
			assertThatThrownBy(() -> service.exists(null))
					.isInstanceOf(NullPointerException.class);
		}
	}

	@Nested
	class GetCategoryTotals {

		private static final LocalDate START = LocalDate.of(2026, 1, 1);
		private static final LocalDate END = LocalDate.of(2026, 1, 31);

		@Test
		void success() {
			final List<PaymentTransactionCategoryTotal> totals = List.of(
					TestPaymentTransactionCategoryTotal.JANUARY_GROCERIES.bdo(),
					TestPaymentTransactionCategoryTotal.JANUARY_RENT.bdo());
			when(storage.getCategoryTotalsInPeriod(START, END))
					.thenReturn(totals);

			final List<PaymentTransactionCategoryTotal> result = service
					.getCategoryTotals(START, END);

			assertThat(result).isSameAs(totals);
		}

		@Test
		void startNull() {
			assertThatThrownBy(() -> service.getCategoryTotals(null, END))
					.isInstanceOf(NullPointerException.class);
		}

		@Test
		void endNull() {
			assertThatThrownBy(() -> service.getCategoryTotals(START, null))
					.isInstanceOf(NullPointerException.class);
		}
	}

	@Nested
	class Get {

		private static final TestPaymentTransaction TRANSACTION = TestPaymentTransaction.RENT;

		@Test
		void success() {
			final PaymentTransaction expected = mock();
			when(storage.find(TRANSACTION.getId()))
					.thenReturn(Optional.of(expected));

			final PaymentTransaction result = service.get(TRANSACTION.getId());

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

		private static final TestPaymentTransaction TRANSACTION = TestPaymentTransaction.RENT;

		@Test
		void success() {
			final LocalDate date = TRANSACTION.getDate();
			final BigDecimal amount = TRANSACTION.getAmount();
			final String description = TRANSACTION.getDescription();
			final long jarId = TRANSACTION.getJar().getId();
			final long accountId = TRANSACTION.getAccount().getId();
			final Long categoryId = TRANSACTION.getCategoryId();
			final String counterparty = TRANSACTION.getCounterparty();
			final PaymentTransactionDirection direction = TRANSACTION
					.getDirection();

			final var action = new PaymentTransactionAction.Create(date, amount,
					description, jarId, accountId, categoryId, counterparty,
					direction);

			when(sequenceService.getNextSequence(date)).thenReturn(4);

			final PaymentTransaction created = mock();
			when(storage.create(argThat(transaction -> {
				assertThat(transaction.getId()).isNull();
				assertThat(transaction.getDate()).isEqualTo(date);
				assertThat(transaction.getSequence()).isEqualTo(4);
				assertThat(transaction.getAmount()).isEqualTo(amount);
				assertThat(transaction.getDescription()).isEqualTo(description);
				assertThat(transaction.getJarId()).isEqualTo(jarId);
				assertThat(transaction.getAccountId()).isEqualTo(accountId);
				assertThat(transaction.getCategoryId()).isEqualTo(categoryId);
				assertThat(transaction.getCounterparty())
						.isEqualTo(counterparty);
				assertThat(transaction.getDirection()).isEqualTo(direction);
				return true;
			}))).thenReturn(created);

			when(jarService.get(jarId)).thenReturn(TRANSACTION.getJar().bdo());
			when(accountService.get(accountId))
					.thenReturn(TRANSACTION.getAccount().bdo());
			when(categoryService.get(categoryId))
					.thenReturn(TRANSACTION.getCategory().bdo());

			final var result = service.create(action);

			assertThat(result).isSameAs(created);
			verify(jarEntryService).create(created);
			verify(accountEntryService).create(created);
		}

		@Test
		void withoutCategory() {
			final var transaction = TestPaymentTransaction.CAFE;
			final long jarId = transaction.getJar().getId();
			final long accountId = transaction.getAccount().getId();
			final var action = createAction(transaction);

			when(jarService.get(jarId)).thenReturn(transaction.getJar().bdo());
			when(accountService.get(accountId))
					.thenReturn(transaction.getAccount().bdo());
			when(sequenceService.getNextSequence(transaction.getDate()))
					.thenReturn(4);

			final PaymentTransaction created = mock();
			when(storage.create(argThat(t -> {
				assertThat(t.getJarId()).isEqualTo(jarId);
				assertThat(t.getAccountId()).isEqualTo(accountId);
				assertThat(t.getCategoryId()).isNull();
				return true;
			}))).thenReturn(created);

			final var result = service.create(action);

			assertThat(result).isSameAs(created);
			verifyNoInteractions(categoryService);
		}

		@Test
		void jarNotFound() {
			final var action = createAction(TRANSACTION);
			when(jarService.get(TRANSACTION.getJar().getId()))
					.thenThrow(MissingEntityException.class);

			assertThatThrownBy(() -> service.create(action))
					.isInstanceOf(MissingEntityException.class);

			verifyNoInteractions(sequenceService, storage, jarEntryService,
					accountEntryService);
		}

		@Test
		void accountNotFound() {
			final var action = createAction(TRANSACTION);
			when(jarService.get(TRANSACTION.getJar().getId()))
					.thenReturn(TRANSACTION.getJar().bdo());
			when(accountService.get(TRANSACTION.getAccount().getId()))
					.thenThrow(MissingEntityException.class);

			assertThatThrownBy(() -> service.create(action))
					.isInstanceOf(MissingEntityException.class);

			verifyNoInteractions(sequenceService, storage, jarEntryService,
					accountEntryService);
		}

		@Test
		void categoryNotFound() {
			final var action = createAction(TRANSACTION);
			when(jarService.get(TRANSACTION.getJar().getId()))
					.thenReturn(TRANSACTION.getJar().bdo());
			when(accountService.get(TRANSACTION.getAccount().getId()))
					.thenReturn(TRANSACTION.getAccount().bdo());
			when(categoryService.get(TRANSACTION.getCategoryId()))
					.thenThrow(MissingEntityException.class);

			assertThatThrownBy(() -> service.create(action))
					.isInstanceOf(MissingEntityException.class);

			verifyNoInteractions(sequenceService, storage, jarEntryService,
					accountEntryService);
		}

		@Test
		void actionNull() {
			assertThatThrownBy(() -> service.create(null))
					.isInstanceOf(NullPointerException.class);
		}

		private static PaymentTransactionAction.Create createAction(
				final TestPaymentTransaction transaction) {
			return new PaymentTransactionAction.Create(transaction.getDate(),
					transaction.getAmount(), transaction.getDescription(),
					transaction.getJar().getId(),
					transaction.getAccount().getId(),
					transaction.getCategoryId(), transaction.getCounterparty(),
					transaction.getDirection());
		}
	}

	@Nested
	class Update {

		private static final TestPaymentTransaction TRANSACTION = TestPaymentTransaction.RENT;

		@Test
		void sameDate() {
			final long id = TRANSACTION.getId();
			final LocalDate date = TRANSACTION.getDate();
			final BigDecimal amount = TRANSACTION.getAmount();
			final String description = TRANSACTION.getDescription();
			final long jarId = TRANSACTION.getJar().getId();
			final long accountId = TRANSACTION.getAccount().getId();
			final Long categoryId = TRANSACTION.getCategoryId();
			final String counterparty = TRANSACTION.getCounterparty();
			final PaymentTransactionDirection direction = TRANSACTION
					.getDirection();

			final var action = new PaymentTransactionAction.Update(date, amount,
					description, jarId, accountId, categoryId, counterparty,
					direction);

			final PaymentTransaction existing = mock();
			when(existing.getDate()).thenReturn(date);

			final PaymentTransaction updated = mock();
			when(storage.find(id)).thenReturn(Optional.of(existing));
			when(storage.update(existing)).thenReturn(updated);

			when(jarService.get(jarId)).thenReturn(TRANSACTION.getJar().bdo());
			when(accountService.get(accountId))
					.thenReturn(TRANSACTION.getAccount().bdo());
			when(categoryService.get(categoryId))
					.thenReturn(TRANSACTION.getCategory().bdo());

			final var result = service.update(id, action);

			assertThat(result).isSameAs(updated);

			final InOrder inOrder = inOrder(storage, jarEntryService,
					accountEntryService, existing);
			inOrder.verify(storage).find(id);
			inOrder.verify(jarEntryService).delete(existing);
			inOrder.verify(accountEntryService).delete(existing);
			inOrder.verify(existing).setAmount(amount);
			inOrder.verify(existing).setDescription(description);
			inOrder.verify(existing).setJarId(jarId);
			inOrder.verify(existing).setAccountId(accountId);
			inOrder.verify(existing).setCategoryId(categoryId);
			inOrder.verify(existing).setCounterparty(counterparty);
			inOrder.verify(existing).setDirection(direction);
			inOrder.verify(storage).update(existing);
			inOrder.verify(jarEntryService).create(updated);
			inOrder.verify(accountEntryService).create(updated);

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
			final long jarId = TRANSACTION.getJar().getId();
			final long accountId = TRANSACTION.getAccount().getId();
			final Long categoryId = TRANSACTION.getCategoryId();
			final String counterparty = TRANSACTION.getCounterparty();
			final PaymentTransactionDirection direction = TRANSACTION
					.getDirection();

			final var action = new PaymentTransactionAction.Update(date, amount,
					description, jarId, accountId, categoryId, counterparty,
					direction);

			final PaymentTransaction existing = mock();
			final LocalDate oldDate = LocalDate.of(2025, 12, 7);
			when(existing.getDate()).thenReturn(oldDate);

			when(sequenceService.getNextSequence(date)).thenReturn(4);

			final PaymentTransaction updated = mock();
			when(storage.find(id)).thenReturn(Optional.of(existing));
			when(storage.update(existing)).thenReturn(updated);

			when(jarService.get(jarId)).thenReturn(TRANSACTION.getJar().bdo());
			when(accountService.get(accountId))
					.thenReturn(TRANSACTION.getAccount().bdo());
			when(categoryService.get(categoryId))
					.thenReturn(TRANSACTION.getCategory().bdo());

			final var result = service.update(id, action);

			assertThat(result).isSameAs(updated);

			final InOrder inOrder = inOrder(storage, jarEntryService,
					accountEntryService, existing);
			inOrder.verify(storage).find(id);
			inOrder.verify(jarEntryService).delete(existing);
			inOrder.verify(accountEntryService).delete(existing);
			inOrder.verify(existing).setDate(date);
			inOrder.verify(existing).setSequence(4);
			inOrder.verify(existing).setAmount(amount);
			inOrder.verify(existing).setDescription(description);
			inOrder.verify(existing).setJarId(jarId);
			inOrder.verify(existing).setAccountId(accountId);
			inOrder.verify(existing).setCategoryId(categoryId);
			inOrder.verify(existing).setCounterparty(counterparty);
			inOrder.verify(existing).setDirection(direction);
			inOrder.verify(storage).update(existing);
			inOrder.verify(jarEntryService).create(updated);
			inOrder.verify(accountEntryService).create(updated);
		}

		@Test
		void jarNotFound() {
			final long id = TRANSACTION.getId();
			final var action = updateAction();

			final PaymentTransaction existing = mock();
			when(storage.find(id)).thenReturn(Optional.of(existing));
			when(jarService.get(TRANSACTION.getJar().getId()))
					.thenThrow(MissingEntityException.class);

			assertThatThrownBy(() -> service.update(id, action))
					.isInstanceOf(MissingEntityException.class);

			verifyNoInteractions(sequenceService, jarEntryService,
					accountEntryService);
			verify(storage, never()).update(existing);
		}

		@Test
		void accountNotFound() {
			final long id = TRANSACTION.getId();
			final var action = updateAction();

			final PaymentTransaction existing = mock();
			when(storage.find(id)).thenReturn(Optional.of(existing));
			when(jarService.get(TRANSACTION.getJar().getId()))
					.thenReturn(TRANSACTION.getJar().bdo());
			when(accountService.get(TRANSACTION.getAccount().getId()))
					.thenThrow(MissingEntityException.class);

			assertThatThrownBy(() -> service.update(id, action))
					.isInstanceOf(MissingEntityException.class);

			verifyNoInteractions(sequenceService, jarEntryService,
					accountEntryService);
			verify(storage, never()).update(existing);
		}

		@Test
		void categoryNotFound() {
			final long id = TRANSACTION.getId();
			final var action = updateAction();

			final PaymentTransaction existing = mock();
			when(storage.find(id)).thenReturn(Optional.of(existing));
			when(jarService.get(TRANSACTION.getJar().getId()))
					.thenReturn(TRANSACTION.getJar().bdo());
			when(accountService.get(TRANSACTION.getAccount().getId()))
					.thenReturn(TRANSACTION.getAccount().bdo());
			when(categoryService.get(TRANSACTION.getCategoryId()))
					.thenThrow(MissingEntityException.class);

			assertThatThrownBy(() -> service.update(id, action))
					.isInstanceOf(MissingEntityException.class);

			verifyNoInteractions(sequenceService, jarEntryService,
					accountEntryService);
			verify(storage, never()).update(existing);
		}

		@Test
		void actionNull() {
			final long id = TRANSACTION.getId();

			assertThatThrownBy(() -> service.update(id, null))
					.isInstanceOf(NullPointerException.class);
		}

		private static PaymentTransactionAction.Update updateAction() {
			return new PaymentTransactionAction.Update(TRANSACTION.getDate(),
					TRANSACTION.getAmount(), TRANSACTION.getDescription(),
					TRANSACTION.getJar().getId(),
					TRANSACTION.getAccount().getId(),
					TRANSACTION.getCategoryId(), TRANSACTION.getCounterparty(),
					TRANSACTION.getDirection());
		}
	}

	@Nested
	class Delete {

		private static final TestPaymentTransaction TRANSACTION = TestPaymentTransaction.RENT;

		@Test
		void success() {
			final long id = TRANSACTION.getId();

			final PaymentTransaction existing = mock();
			when(storage.find(id)).thenReturn(Optional.of(existing));

			service.delete(id);

			final InOrder inOrder = inOrder(storage, jarEntryService,
					accountEntryService);
			inOrder.verify(storage).find(id);
			inOrder.verify(jarEntryService).delete(existing);
			inOrder.verify(accountEntryService).delete(existing);
			inOrder.verify(storage).delete(existing);
		}
	}
}
