package org.egov.filestore.persistence.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AbstractPersistableTest {

	private static final class TestPersistable extends AbstractPersistable<Long> {
		private Long id;

		@Override
		public Long getId() {
			return id;
		}

		@Override
		protected void setId(Long id) {
			this.id = id;
		}
	}

	@Test
	void isNew_whenIdNull() {
		TestPersistable entity = new TestPersistable();
		assertTrue(entity.isNew());
	}

	@Test
	void isNew_whenIdSet() {
		TestPersistable entity = new TestPersistable();
		entity.setId(1L);
		assertFalse(entity.isNew());
	}

	@Test
	void getVersion_defaultNull() {
		assertNull(new TestPersistable().getVersion());
	}

	@Test
	void toString_includesTypeAndId() {
		TestPersistable entity = new TestPersistable();
		entity.setId(42L);
		assertTrue(entity.toString().contains("42"));
	}
}