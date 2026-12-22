package com.cvesters.moneyjars.budget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.cvesters.moneyjars.budget.bdo.BudgetLine;
import com.cvesters.moneyjars.budget.bdo.BudgetLineAction;
import com.cvesters.moneyjars.category.CategoryService;
import com.cvesters.moneyjars.common.exceptions.DuplicateEntityException;
import com.cvesters.moneyjars.common.exceptions.MissingEntityException;

class BudgetLineServiceTest {

	private static final long LINE_ID = 1L;

	private final BudgetService budgetService = mock();
	private final CategoryService categoryService = mock();
	private final BudgetLineStorageGateway storage = mock();
	private final BudgetLineService service = new BudgetLineService(
			budgetService, categoryService, storage);

	@Nested
	class GetAllByBudget {

		private static final long BUDGET_ID = 1L;

		@Test
		void success() {
			final BudgetLine expected = mock();
			when(storage.getAllByBudget(BUDGET_ID))
					.thenReturn(List.of(expected));

			final List<BudgetLine> result = service.getAllByBudget(BUDGET_ID);

			assertThat(result).containsExactly(expected);
		}
	}

	@Nested
	class Get {

		@Test
		void success() {
			final BudgetLine expected = mock();
			when(storage.find(LINE_ID)).thenReturn(Optional.of(expected));

			final BudgetLine result = service.get(LINE_ID);

			assertThat(result).isSameAs(expected);
		}

		@Test
		void notFound() {
			when(storage.find(LINE_ID)).thenReturn(Optional.empty());

			assertThatThrownBy(() -> service.get(LINE_ID))
					.isInstanceOf(MissingEntityException.class);
		}
	}

	@Nested
	class Create {

		private static final TestBudgetLine LINE = TestBudgetLine.NOVEMBER_RENT;
		private static final long BUDGET_ID = LINE.getBudget().getId();
		private static final long CATEGORY_ID = LINE.getCategory().getId();

		@Test
		void success() {
			final BudgetLineAction.Create action = mock();
			when(action.budgetId()).thenReturn(BUDGET_ID);
			when(action.categoryId()).thenReturn(CATEGORY_ID);
			when(budgetService.get(BUDGET_ID))
					.thenReturn(LINE.getBudget().bdo());
			when(categoryService.get(CATEGORY_ID))
					.thenReturn(LINE.getCategory().bdo());
			when(storage.exists(BUDGET_ID, CATEGORY_ID)).thenReturn(false);

			final BudgetLine create = mock();
			when(action.toBdo()).thenReturn(create);

			final BudgetLine created = mock();
			when(storage.create(create)).thenReturn(created);

			final BudgetLine result = service.create(action);

			assertThat(result).isSameAs(created);
		}

		@Test
		void duplicateCategory() {
			final BudgetLineAction.Create action = mock();
			when(action.budgetId()).thenReturn(BUDGET_ID);
			when(action.categoryId()).thenReturn(CATEGORY_ID);
			when(budgetService.get(BUDGET_ID))
					.thenReturn(LINE.getBudget().bdo());
			when(categoryService.get(CATEGORY_ID))
					.thenReturn(LINE.getCategory().bdo());
			when(storage.exists(BUDGET_ID, CATEGORY_ID)).thenReturn(true);

			assertThatThrownBy(() -> service.create(action))
					.isInstanceOf(DuplicateEntityException.class);

			verify(storage, never()).create(any());
		}

		@Test
		void budgetNotFound() {
			final BudgetLineAction.Create action = mock();
			when(action.budgetId()).thenReturn(BUDGET_ID);
			when(action.categoryId()).thenReturn(CATEGORY_ID);
			when(budgetService.get(BUDGET_ID))
					.thenThrow(MissingEntityException.class);

			assertThatThrownBy(() -> service.create(action))
					.isInstanceOf(MissingEntityException.class);

			verifyNoInteractions(storage);
		}

		@Test
		void categoryNotFound() {
			final BudgetLineAction.Create action = mock();
			when(action.budgetId()).thenReturn(BUDGET_ID);
			when(action.categoryId()).thenReturn(CATEGORY_ID);
			when(budgetService.get(BUDGET_ID))
					.thenReturn(LINE.getBudget().bdo());
			when(categoryService.get(CATEGORY_ID))
					.thenThrow(MissingEntityException.class);

			assertThatThrownBy(() -> service.create(action))
					.isInstanceOf(MissingEntityException.class);

			verifyNoInteractions(storage);
		}

		@Test
		void actionNull() {
			assertThatThrownBy(() -> service.create(null))
					.isInstanceOf(NullPointerException.class);
		}
	}

	@Nested
	class Update {

		@Test
		void success() {
			final BudgetLineAction.Update action = mock();
			final BudgetLine existing = mock();
			final BudgetLine updated = mock();
			when(storage.find(LINE_ID)).thenReturn(Optional.of(existing));
			when(storage.update(existing)).thenReturn(updated);

			final BudgetLine result = service.update(LINE_ID, action);

			assertThat(result).isSameAs(updated);

			final InOrder inOrder = inOrder(storage, action);
			inOrder.verify(storage).find(LINE_ID);
			inOrder.verify(action).applyOn(existing);
			inOrder.verify(storage).update(existing);
		}

		@Test
		void actionNull() {
			assertThatThrownBy(() -> service.update(LINE_ID, null))
					.isInstanceOf(NullPointerException.class);
		}
	}

	@Nested
	class Delete {

		@Test
		void success() {
			final BudgetLine existing = mock();
			when(storage.find(LINE_ID)).thenReturn(Optional.of(existing));

			service.delete(LINE_ID);

			final InOrder inOrder = inOrder(storage);
			inOrder.verify(storage).find(LINE_ID);
			inOrder.verify(storage).delete(existing);
		}

		@Test
		void notFound() {
			when(storage.find(LINE_ID)).thenReturn(Optional.empty());

			assertThatThrownBy(() -> service.delete(LINE_ID))
					.isInstanceOf(MissingEntityException.class);

			verify(storage).find(LINE_ID);
			verifyNoMoreInteractions(storage);
		}
	}
}
