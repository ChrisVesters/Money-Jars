package com.cvesters.moneyjars.transaction;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

import jakarta.transaction.Transactional;

import org.springframework.stereotype.Service;

import com.cvesters.moneyjars.account.AccountEntryService;
import com.cvesters.moneyjars.account.AccountService;
import com.cvesters.moneyjars.account.bdo.Account;
import com.cvesters.moneyjars.common.exceptions.MissingEntityException;
import com.cvesters.moneyjars.transaction.bdo.AccountTransferTransaction;
import com.cvesters.moneyjars.transaction.bdo.AccountTransferTransactionAction;

@Service
public class AccountTransferTransactionService {

	private final TransactionSequenceService sequenceService;
	private final AccountService accountService;
	private final AccountEntryService accountEntryService;

	private final AccountTransferTransactionStorageGateway storage;

	public AccountTransferTransactionService(
			final TransactionSequenceService sequenceService,
			final AccountService accountService,
			final AccountEntryService accountEntryService,
			final AccountTransferTransactionStorageGateway storage) {
		this.sequenceService = sequenceService;
		this.accountService = accountService;
		this.accountEntryService = accountEntryService;
		this.storage = storage;
	}

	public AccountTransferTransaction get(final long id) {
		return storage.find(id).orElseThrow(MissingEntityException::new);
	}

	@Transactional
	public AccountTransferTransaction create(
			final AccountTransferTransactionAction.Create action) {
		Objects.requireNonNull(action);

		final Account sourceAccount = accountService.get(action.sourceAccountId());
		final Account targetAccount = accountService.get(action.targetAccountId());

		final LocalDate date = action.date();
		final int sequence = sequenceService.getNextSequence(date);

		final BigDecimal amount = action.amount();
		final String description = action.description();
		final long sourceAccountId = sourceAccount.getId();
		final long targetAccountId = targetAccount.getId();

		final var transaction = new AccountTransferTransaction(date, sequence,
				amount, description, sourceAccountId, targetAccountId);

		final AccountTransferTransaction created = storage.create(transaction);
		accountEntryService.create(created);

		return created;
	}

	@Transactional
	public AccountTransferTransaction update(final long id,
			final AccountTransferTransactionAction.Update action) {
		Objects.requireNonNull(action);

		final AccountTransferTransaction transaction = get(id);
		final Account sourceAccount = accountService.get(action.sourceAccountId());
		final Account targetAccount = accountService.get(action.targetAccountId());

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
		transaction.setSourceAccountId(sourceAccount.getId());
		transaction.setTargetAccountId(targetAccount.getId());

		final AccountTransferTransaction updated = storage.update(transaction);
		accountEntryService.create(updated);

		return updated;
	}

	@Transactional
	public void delete(final long id) {
		final AccountTransferTransaction transaction = get(id);
		accountEntryService.delete(transaction);
		storage.delete(transaction);
	}
}
