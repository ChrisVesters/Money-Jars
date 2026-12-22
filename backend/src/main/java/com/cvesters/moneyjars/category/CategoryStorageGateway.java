package com.cvesters.moneyjars.category;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.cvesters.moneyjars.category.bdo.Category;
import com.cvesters.moneyjars.category.dao.CategoryDao;

@Service
public class CategoryStorageGateway {

	private final CategoryRepository repository;

	public CategoryStorageGateway(final CategoryRepository repository) {
		this.repository = repository;
	}

	public List<Category> getAll() {
		return repository.findAll().stream().map(CategoryDao::toBdo).toList();
	}

	public Optional<Category> find(final long id) {
		return repository.findById(id).map(CategoryDao::toBdo);
	}

	public Category create(final Category Category) {
		Objects.requireNonNull(Category);

		final var dao = new CategoryDao(Category);
		final CategoryDao created = repository.save(dao);

		return created.toBdo();
	}

	public Category update(final Category Category) {
		Objects.requireNonNull(Category);

		final CategoryDao found = repository.findById(Category.getId())
				.orElseThrow(IllegalArgumentException::new);
		found.updateWith(Category);
		final CategoryDao updated = repository.save(found);

		return updated.toBdo();
	}

	public void delete(final Category category) {
		Objects.requireNonNull(category);

		final CategoryDao found = repository.findById(category.getId())
				.orElseThrow(IllegalArgumentException::new);
		repository.delete(found);
	}
}
