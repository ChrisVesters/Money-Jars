package com.cvesters.moneyjars.jar;

import java.util.List;
import java.util.Objects;

import jakarta.transaction.Transactional;

import org.springframework.stereotype.Service;

import com.cvesters.moneyjars.common.exceptions.MissingEntityException;
import com.cvesters.moneyjars.jar.bdo.Jar;
import com.cvesters.moneyjars.jar.bdo.JarAction;

@Service
public class JarService {

	private final JarStorageGateway storage;

	public JarService(final JarStorageGateway storage) {
		this.storage = storage;
	}

	public List<Jar> getAll() {
		return storage.getAll();
	}

	public Jar get(final long id) {
		return storage.find(id).orElseThrow(MissingEntityException::new);
	}

	public Jar create(final JarAction.Create action) {
		Objects.requireNonNull(action);

		final Jar jar = action.toBdo();
		return storage.create(jar);
	}

	@Transactional
	public Jar update(final long id, final JarAction.Update action) {
		Objects.requireNonNull(action);

		final Jar jar = get(id);
		action.applyOn(jar);

		return storage.update(jar);
	}

	@Transactional
	public void delete(final long id) {
		final Jar jar = get(id);

		storage.delete(jar);
	}
}
