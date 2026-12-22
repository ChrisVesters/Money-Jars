package com.cvesters.moneyjars.budget;

import java.util.List;
import java.util.Objects;

import jakarta.transaction.Transactional;

import org.springframework.stereotype.Service;

import com.cvesters.moneyjars.budget.bdo.Budget;
import com.cvesters.moneyjars.budget.bdo.BudgetLine;
import com.cvesters.moneyjars.budget.bdo.BudgetLineAction;
import com.cvesters.moneyjars.category.CategoryService;
import com.cvesters.moneyjars.category.bdo.Category;
import com.cvesters.moneyjars.common.exceptions.DuplicateEntityException;
import com.cvesters.moneyjars.common.exceptions.MissingEntityException;

@Service
public class BudgetLineService {

	private final BudgetService budgetService;
	private final CategoryService categoryService;

	private final BudgetLineStorageGateway storageGateway;

	public BudgetLineService(final BudgetService budgetService,
			final CategoryService categoryService,
			final BudgetLineStorageGateway storageGateway) {
		this.budgetService = budgetService;
		this.categoryService = categoryService;
		this.storageGateway = storageGateway;
	}

	public List<BudgetLine> getAllByBudget(final long budgetId) {
		return storageGateway.getAllByBudget(budgetId);
	}

	public BudgetLine get(final long id) {
		return storageGateway.find(id).orElseThrow(MissingEntityException::new);
	}

	@Transactional
	public BudgetLine create(final BudgetLineAction.Create action) {
		Objects.requireNonNull(action);

		final Budget budget = budgetService.get(action.budgetId());
		final Category category = categoryService.get(action.categoryId());

		if (storageGateway.exists(budget.getId(), category.getId())) {
			throw new DuplicateEntityException();
		}

		final BudgetLine line = action.toBdo();
		return storageGateway.create(line);
	}

	@Transactional
	public BudgetLine update(final long id,
			final BudgetLineAction.Update action) {
		Objects.requireNonNull(action);

		final BudgetLine line = get(id);
		action.applyOn(line);

		return storageGateway.update(line);
	}

	@Transactional
	public void delete(final long id) {
		final BudgetLine line = get(id);

		storageGateway.delete(line);
	}
}
