package com.cvesters.moneyjars.account;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import jakarta.transaction.Transactional;

import org.springframework.stereotype.Service;

import com.cvesters.moneyjars.account.bdo.AccountEntry;
import com.cvesters.moneyjars.common.bdo.PagedResult;
import com.cvesters.moneyjars.common.exceptions.MissingEntityException;
import com.cvesters.moneyjars.transaction.bdo.AccountTransferTransaction;
import com.cvesters.moneyjars.transaction.bdo.PaymentTransaction;
import com.cvesters.moneyjars.transaction.bdo.Transaction;
import com.cvesters.moneyjars.transaction.bdo.TransactionSearch;

@Service
public class AccountEntryService {

	private final AccountEntryStorageGateway gateway;

	public AccountEntryService(final AccountEntryStorageGateway gateway) {
		this.gateway = gateway;
	}

	public boolean exists(final long accountId) {
		return gateway.exists(accountId);
	}

	public Optional<AccountEntry> findLast(final long accountId) {
		return gateway.findLast(accountId);
	}

	public List<AccountEntry> getAll(final long accountId) {
		return gateway.getAll(accountId);
	}

	public PagedResult<Transaction> searchTransactions(final long accountId,
			final TransactionSearch query) {
		Objects.requireNonNull(query);

		return gateway.findTransactions(accountId, query);
	}

	@Transactional
	public void create(final PaymentTransaction transaction) {
		Objects.requireNonNull(transaction);

		book(transaction);
	}

	@Transactional
	public void create(final AccountTransferTransaction transaction) {
		Objects.requireNonNull(transaction);

		book(transaction, transaction.getSourceAccountId());
		book(transaction, transaction.getTargetAccountId());
	}

	@Transactional
	public void delete(final PaymentTransaction transaction) {
		Objects.requireNonNull(transaction);

		unbook(transaction, transaction.getAccountId());
	}

	@Transactional
	public void delete(final AccountTransferTransaction transaction) {
		Objects.requireNonNull(transaction);

		unbook(transaction, transaction.getSourceAccountId());
		unbook(transaction, transaction.getTargetAccountId());
	}

	private void book(final PaymentTransaction transaction) {
		final long accountId = transaction.getAccountId();
		final LocalDate date = transaction.getDate();
		final int sequence = transaction.getSequence();
		final BigDecimal amount = transaction.getSignedAmount();

		final AccountEntry entry = gateway.findBefore(accountId, date, sequence)
				.map(previous -> previous.next(transaction))
				.orElseGet(() -> AccountEntry.first(transaction));

		final List<AccountEntry> nextEntries = gateway.getAllAfter(accountId,
				date, sequence);
		nextEntries.forEach(e -> e.shift(amount));

		gateway.create(entry);
		gateway.updateAll(nextEntries);
	}

	private void book(final AccountTransferTransaction transaction,
			final long accountId) {
		final LocalDate date = transaction.getDate();
		final int sequence = transaction.getSequence();
		final BigDecimal amount = transaction.getSignedAmount(accountId);

		final AccountEntry entry = gateway.findBefore(accountId, date, sequence)
				.map(previous -> previous.next(transaction))
				.orElseGet(() -> AccountEntry.first(accountId, transaction));

		final List<AccountEntry> nextEntries = gateway.getAllAfter(accountId,
				date, sequence);
		nextEntries.forEach(e -> e.shift(amount));

		gateway.create(entry);
		gateway.updateAll(nextEntries);
	}

	private void unbook(final Transaction transaction, final long accountId) {
		final long transactionId = transaction.getId();
		final LocalDate date = transaction.getDate();
		final int sequence = transaction.getSequence();

		final AccountEntry entry = gateway
				.findByAccountIdAndTransactionId(accountId, transactionId)
				.orElseThrow(MissingEntityException::new);

		final BigDecimal amount = entry.getAmount().negate();

		final List<AccountEntry> nextEntries = gateway.getAllAfter(accountId,
				date, sequence);
		nextEntries.forEach(e -> e.shift(amount));

		gateway.delete(entry);
		gateway.updateAll(nextEntries);
	}
}
