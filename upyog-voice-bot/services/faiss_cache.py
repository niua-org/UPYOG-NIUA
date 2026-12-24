"""knowledge.faiss contains the FAISS index, JSON lines, JSON metadata and its 8-byte length."""
import fcntl
import hashlib
import json
import mmap
import os
import tempfile
from contextlib import contextmanager
from datetime import datetime, timedelta, timezone

import faiss
import numpy as np

IST = timezone(timedelta(hours=5, minutes=30), "IST")
DIMENSION = 768
# Write 128 vectors at a time to limit memory use.
BATCH_SIZE = 128
FILENAME = "knowledge.faiss"


def _metadata_hash(metadata):
    return hashlib.sha256(json.dumps(metadata, sort_keys=True).encode()).hexdigest()


@contextmanager
def cache_lock(root, *, write=False):
    """Keep writers serialized while readers pin a consistent file."""
    if write:
        root.mkdir(parents=True, exist_ok=True)
    # fd is the file descriptor, a number that identifies the open folder.
    fd = os.open(root, os.O_RDONLY | os.O_DIRECTORY)
    try:
        # Lock the folder because each update replaces the cache file.
        # LOCK_EX allows one writer. LOCK_SH lets multiple readers share the lock.
        fcntl.flock(fd, fcntl.LOCK_EX if write else fcntl.LOCK_SH)
        if write:
            (root / ".knowledge.tmp").unlink(missing_ok=True)
        yield
    finally:
        os.close(fd)


def _finish(path, metadata):
    """Append checksummed metadata and the UTF-8 byte length needed to locate it."""
    # rb means read binary. Read the index and documents as raw bytes.
    with path.open("rb") as stream:
        # SHA-256 creates a checksum to detect corruption. hexdigest() returns it as text.
        metadata["payload_sha256"] = hashlib.file_digest(stream, "sha256").hexdigest()
    # Protect the file checksum along with the other metadata.
    metadata["metadata_sha256"] = _metadata_hash(metadata)
    # dumps() turns the dictionary into JSON text. UTF-8 converts the text to bytes.
    encoded = json.dumps(metadata, ensure_ascii=False).encode("utf-8")
    # ab means append binary. Add metadata without overwriting existing data.
    with path.open("ab") as stream:
        stream.write(encoded)
        # Save the length in 8 bytes. "little" puts the least significant byte first.
        stream.write(len(encoded).to_bytes(8, "little"))


def write_snapshot(root, version, rows, encode, *, scope):
    """Validate the new file before a single atomic replace under the writer lock."""
    # staged is the temporary file we check before replacing the live cache.
    staged = root / ".knowledge.tmp"
    try:
        _write_index(staged, rows, encode)
        offsets = _write_documents(staged, rows)
        _finish(staged, dict(scope=scope, version=version, count=len(rows), offsets=offsets))
        snapshot = Snapshot(root, scope, filename=staged.name)
        if snapshot.version != version or any(snapshot._document(i) != row for i, row in enumerate(rows)):
            raise ValueError("Saved documents do not match the input records")
        # Replace the old cache only after all checks pass.
        os.replace(staged, root / FILENAME)
        return snapshot
    finally:
        staged.unlink(missing_ok=True)


def _write_index(path, rows, encode):
    """Collect batches on the cache volume and serialize a disk-backed FAISS view."""
    if not rows:
        # Skip memory mapping for an empty index.
        faiss.write_index(faiss.IndexFlatL2(DIMENSION), str(path))
        return

    # Store temporary vectors on the same disk as the cache.
    with tempfile.TemporaryFile(dir=path.parent) as stream:
        _write_batches(stream, rows, encode)
        # Make sure FAISS can read the last batch.
        stream.flush()
        # mmap gives access to file bytes through memory. A length of 0 maps the whole file.
        with mmap.mmap(stream.fileno(), 0, access=mmap.ACCESS_READ) as mapping:
            index = faiss.IndexFlatL2(DIMENSION)
            # uint8 lets us view the vectors one byte at a time without copying them.
            codes = np.frombuffer(mapping, dtype=np.uint8)
            try:
                # swig_ptr gives FAISS the memory address of the mapped bytes.
                index.codes = faiss.MaybeOwnedVectorUInt8.create_view(
                    faiss.swig_ptr(codes), codes.size, index.codes.owner
                )
                # ntotal is the vector count. Set it here because we skipped index.add().
                index.ntotal = len(rows)
                faiss.write_index(index, str(path))
            finally:
                # Release both views before closing the file mapping.
                del index, codes


def _write_batches(stream, rows, encode):
    """Write contiguous vectors in document order so FAISS IDs match record offsets."""
    for start in range(0, len(rows), BATCH_SIZE):
        batch = rows[start:start + BATCH_SIZE]
        texts = []
        for row in batch:
            # Use the answer when there is no question.
            text = row["question"] or row["answer"]
            texts.append(f"{row['module']} {text}".strip())

        # dtype sets the number format. FAISS expects 32-bit floating-point values.
        vectors = np.asarray(encode(texts), dtype=np.float32)
        if vectors.shape != (len(batch), DIMENSION) or not np.isfinite(vectors).all():
            raise ValueError("Invalid MPNet embeddings")
        # Keep vectors in document order so each ID finds the right text.
        stream.write(np.ascontiguousarray(vectors).data)
        # Free this batch before creating the next one.
        del vectors


def _write_documents(path, rows):
    """Store one UTF-8 JSON record per line and track byte boundaries, including EOF."""
    # ab means append binary. Write the documents after the index.
    with path.open("ab") as stream:
        # tell() gives the current byte position. Each offset marks a document boundary.
        offsets = [stream.tell()]
        for row in rows:
            line = json.dumps(row, ensure_ascii=False) + "\n"
            stream.write(line.encode("utf-8"))
            offsets.append(stream.tell())
    return offsets


class Snapshot:
    """Pin the index and document mappings to a single validated generation."""

    def __init__(self, folder, scope, *, filename=FILENAME):
        """Check boundaries and checksums before letting FAISS read the index."""
        index_path = folder / filename
        # rb means read binary. Open the saved cache without changing it.
        with index_path.open("rb") as stream:
            # fileno() returns the file descriptor. fstat() gives the file size and timestamps.
            stat = os.fstat(stream.fileno())
            if stat.st_size <= 8:
                raise ValueError("Incomplete FAISS cache")
            self._data = mmap.mmap(stream.fileno(), 0, access=mmap.ACCESS_READ)
        # The last 8 bytes tell us how long the metadata is.
        length = int.from_bytes(self._data[-8:], "little")
        start = stat.st_size - 8 - length
        if length == 0 or start <= 0:
            raise ValueError("Invalid metadata length")
        metadata = json.loads(self._data[start:-8])
        if not isinstance(metadata, dict) or metadata.pop("metadata_sha256", None) != _metadata_hash(metadata):
            raise ValueError("Invalid metadata checksum")
        if metadata["scope"] != scope:
            raise ValueError("Cache belongs to a different tenant, model or MDMS endpoint")
        with memoryview(self._data) as mapped:
            if hashlib.sha256(mapped[:start]).hexdigest() != metadata["payload_sha256"]:
                raise ValueError("Invalid FAISS or document checksum")

        count = metadata["count"]
        offsets = metadata["offsets"]
        if (type(count) is not int or count < 0 or len(offsets) != count + 1
                or offsets[-1] != start
                or any(type(offset) is not int for offset in offsets)
                or offsets[0] <= 0 or any(offsets[i] >= offsets[i + 1] for i in range(count))):
            raise ValueError("Invalid document offsets")

        # Let the OS load vector data into RAM as needed.
        flags = faiss.IO_FLAG_MMAP_IFC | faiss.IO_FLAG_READ_ONLY
        index = faiss.read_index(str(index_path), flags)
        if (not isinstance(index, faiss.IndexFlatL2) or index.d != DIMENSION
                or index.ntotal != count or (count and index.codes.is_owned)):
            raise ValueError("Expected a memory-mapped MPNet index with one vector per record")
        self.folder = folder
        self.index = index
        self.count = count
        self._offsets = offsets
        self.version = metadata["version"]
        # st_mtime is the last file modification time. Show it in India Standard Time (IST).
        saved = datetime.fromtimestamp(stat.st_mtime, IST)
        self.saved_at = saved.strftime("%d %b %Y, %I:%M:%S %p %Z")

    def _document(self, row_id):
        """Decode only the matching JSON line, using the FAISS ID as an offset index."""
        # Two offsets mark where the document starts and ends.
        start, end = self._offsets[row_id:row_id + 2]
        return json.loads(self._data[start:end])

    def search(self, vector, threshold, limit):
        """Return up to limit nearest records with squared L2 distance strictly below threshold."""
        if limit <= 0 or not self.count:
            return []
        query = np.asarray(vector, dtype=np.float32).reshape(1, DIMENSION)
        # ids are document row numbers. Smaller distances mean closer matches.
        distances, ids = self.index.search(query, min(limit, self.count))
        return [self._document(int(i)) for distance, i in zip(distances[0], ids[0])
                if 0 <= i < self.count and distance < threshold]
