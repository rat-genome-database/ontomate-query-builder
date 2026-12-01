package edu.mcw.rgd.dao;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Shared handling of the pmid lists the curation pages look things up by.
 *
 * Every read on these pages is driven by the pmids Solr already placed on the current
 * result page, so lookups are bounded primary-key probes rather than anything that
 * scales with the pubmed corpus the Solr index is built from.
 */
final class PmidBatch {

	/**
	 * Upper bound on a single batch lookup. One curation page is 20 hits (the 'rows'
	 * default of the Solr /browse handler), so this is slack rather than a limit.
	 * A caller that genuinely needs flags for thousands of papers at once wants to
	 * filter on a Solr field instead of asking these tables row by row.
	 */
	static final int MAX_BATCH_SIZE = 500;

	private PmidBatch() {
	}

	/** Trimmed, de-duplicated, non-empty pmids, capped at {@link #MAX_BATCH_SIZE}. */
	static List<String> normalize(Collection<String> pmids) {
		if (pmids == null || pmids.isEmpty()) return Collections.emptyList();

		Collection<String> distinct = new LinkedHashSet<>();
		for (String pmid : pmids) {
			if (pmid == null) continue;
			String trimmed = pmid.trim();
			if (!trimmed.isEmpty()) distinct.add(trimmed);
		}

		List<String> keys = new ArrayList<>(distinct);
		return keys.size() > MAX_BATCH_SIZE ? keys.subList(0, MAX_BATCH_SIZE) : keys;
	}

	/**
	 * A comma separated run of bind placeholders, one per pmid.
	 *
	 * Spelled out rather than bound as a Postgres array so the queries stay ordinary
	 * JDBC and read the same as the rest of these DAOs.
	 */
	static String placeholders(int pmidCount) {
		StringBuilder sql = new StringBuilder();
		for (int i = 0; i < pmidCount; i++) {
			sql.append(i == 0 ? "?" : ",?");
		}
		return sql.toString();
	}
}
