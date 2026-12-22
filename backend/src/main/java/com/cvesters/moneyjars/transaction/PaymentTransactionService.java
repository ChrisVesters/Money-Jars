package com.cvesters.moneyjars.transaction;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import jakarta.transaction.Transactional;

import org.springframework.stereotype.Service;

import com.cvesters.moneyjars.account.AccountEntryService;
import com.cvesters.moneyjars.account.AccountService;
import com.cvesters.moneyjars.account.bdo.Account;
import com.cvesters.moneyjars.category.CategoryService;
import com.cvesters.moneyjars.category.bdo.Category;
import com.cvesters.moneyjars.common.exceptions.MissingEntityException;
import com.cvesters.moneyjars.jar.JarEntryService;
import com.cvesters.moneyjars.jar.JarService;
import com.cvesters.moneyjars.jar.bdo.Jar;
import com.cvesters.moneyjars.transaction.bdo.PaymentTransaction;
import com.cvesters.moneyjars.transaction.bdo.PaymentTransactionAction;
import com.cvesters.moneyjars.transaction.bdo.PaymentTransactionCategoryTotal;
import com.cvesters.moneyjars.transaction.bdo.PaymentTransactionDirection;
import com.cvesters.moneyjars.transaction.bdo.PaymentTransactionFilter;

@Service
public class PaymentTransactionService {

	private final TransactionSequenceService sequenceService;
	private final JarService jarService;
	private final AccountService accountService;
	private final CategoryService categoryService;
	private final JarEntryService jarEntryService;
	private final AccountEntryService accountEntryService;

	private final PaymentTransactionStorageGateway storage;

	public PaymentTransactionService(
			final TransactionSequenceService sequenceService,
			final JarService jarService, final AccountService accountService,
			final CategoryService categoryService,
			final JarEntryService jarEntryService,
			final AccountEntryService accountEntryService,
			final PaymentTransactionStorageGateway storage) {
		this.sequenceService = sequenceService;
		this.jarService = jarService;
		this.accountService = accountService;
		this.categoryService = categoryService;
		this.jarEntryService = jarEntryService;
		this.accountEntryService = accountEntryService;
		this.storage = storage;
	}

	public boolean exists(final PaymentTransactionFilter filter) {
		Objects.requireNonNull(filter);

		return storage.exists(filter);
	}

	public List<PaymentTransactionCategoryTotal> getCategoryTotals(
			final LocalDate start, final LocalDate end) {
		Objects.requireNonNull(start);
		Objects.requireNonNull(end);

		return storage.getCategoryTotalsInPeriod(start, end);
	}

	public PaymentTransaction get(final long id) {
		return storage.find(id).orElseThrow(MissingEntityException::new);
	}

	@Transactional
	public PaymentTransaction create(
			final PaymentTransactionAction.Create action) {
		Objects.requireNonNull(action);

		final Jar jar = jarService.get(action.jarId());
		final Account account = accountService.get(action.accountId());
		final Long categoryId = getCategoryId(action.categoryId());

		final LocalDate date = action.date();
		final int sequence = sequenceService.getNextSequence(date);

		final BigDecimal amount = action.amount();
		final String description = action.description();
		final long jarId = jar.getId();
		final long accountId = account.getId();
		final String counterparty = action.counterparty();
		final PaymentTransactionDirection direction = action.direction();

		final var transaction = new PaymentTransaction(date, sequence, amount,
				description, jarId, accountId, categoryId, counterparty,
				direction);

		final PaymentTransaction created = storage.create(transaction);
		jarEntryService.create(created);
		accountEntryService.create(created);

		return created;
	}

	@Transactional
	public PaymentTransaction update(final long id,
			final PaymentTransactionAction.Update action) {
		Objects.requireNonNull(action);

		final PaymentTransaction transaction = get(id);
		final Jar jar = jarService.get(action.jarId());
		final Account account = accountService.get(action.accountId());
		final Long categoryId = getCategoryId(action.categoryId());

		jarEntryService.delete(transaction);
		accountEntryService.delete(transaction);

		final LocalDate currentDate = transaction.getDate();
		final LocalDate newDate = action.date();
		if (!currentDate.equals(newDate)) {
			transaction.setDate(newDate);
			final int sequence = sequenceService.getNextSequence(newDate);
			transaction.setSequence(sequence);
		}

		transaction.setAmount(action.amount());
		transaction.setDescription(action.description());
		transaction.setJarId(jar.getId());
		transaction.setAccountId(account.getId());
		transaction.setCategoryId(categoryId);
		transaction.setCounterparty(action.counterparty());
		transaction.setDirection(action.direction());

		final PaymentTransaction updated = storage.update(transaction);
		jarEntryService.create(updated);
		accountEntryService.create(updated);

		return updated;
	}

	@Transactional
	public void delete(final long id) {
		final PaymentTransaction transaction = get(id);
		jarEntryService.delete(transaction);
		accountEntryService.delete(transaction);
		storage.delete(transaction);
	}

	private Long getCategoryId(final Long categoryId) {
		return Optional.ofNullable(categoryId)
				.map(categoryService::get)
				.map(Category::getId)
				.orElse(null);
	}
}
