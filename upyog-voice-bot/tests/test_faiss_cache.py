import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import numpy as np

from services import faiss_cache as cache


class DiskCacheTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.rows = [dict(question=str(i), answer=f"उत्तर {i}", module="", source="test")
                     for i in range(cache.BATCH_SIZE * 2 + 1)]

    @staticmethod
    def encode(texts):
        # Use the row ID to check that each vector finds the right document.
        vectors = np.zeros((len(texts), cache.DIMENSION), dtype=np.float32)
        vectors[:, 0] = [int(text) for text in texts]
        return vectors

    def save(self, rows, encode):
        return cache.write_snapshot(self.root, "version", rows, encode, scope="test")

    def test_batch_order_and_compatibility(self):
        sizes = []

        def encode(texts):
            sizes.append(len(texts))
            return self.encode(texts)

        # Fail if ingestion uses index.add() to collect vectors in RAM.
        with patch.object(cache.faiss.IndexFlatL2, "add", side_effect=AssertionError):
            self.save(self.rows, encode)
        self.assertEqual(sizes, [cache.BATCH_SIZE, cache.BATCH_SIZE, 1])
        # Compare only the index. The rest of the file holds text and metadata.
        reference = cache.faiss.IndexFlatL2(cache.DIMENSION)
        reference.add(self.encode([row["question"] for row in self.rows]))
        expected = cache.faiss.serialize_index(reference).tobytes()
        # rb means read binary. Compare the exact bytes saved by FAISS.
        with (self.root / cache.FILENAME).open("rb") as stream:
            self.assertEqual(stream.read(len(expected)), expected)
        snapshot = cache.Snapshot(self.root, "test")
        self.assertFalse(snapshot.index.codes.is_owned)
        for i in (0, cache.BATCH_SIZE - 1, cache.BATCH_SIZE, len(self.rows) - 1):
            self.assertEqual(snapshot.search(self.encode([str(i)]), 0.1, 3), [self.rows[i]])
        self.assertEqual(list(self.root.iterdir()), [self.root / cache.FILENAME])

    def test_failed_batch_preserves_previous_snapshot(self):
        self.save(self.rows[:1], self.encode)

        def encode(texts):
            vectors = self.encode(texts)
            # Make the second batch fail.
            if texts[0] != "0":
                vectors[0, 0] = np.nan
            return vectors

        with self.assertRaisesRegex(ValueError, "Invalid MPNet"):
            self.save(self.rows, encode)
        self.assertEqual(cache.Snapshot(self.root, "test").count, 1)
        self.assertEqual(list(self.root.iterdir()), [self.root / cache.FILENAME])

    # Empty input should work without an embedding model.
    def test_empty_snapshot(self):
        self.assertEqual(self.save([], None).count, 0)
