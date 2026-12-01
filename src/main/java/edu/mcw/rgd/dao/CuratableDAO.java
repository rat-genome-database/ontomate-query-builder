package edu.mcw.rgd.dao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;

/**
 * Reads and writes the "Not Curatable" flag the OntoMate curation pages show next to
 * each paper, backed by the ontomate_pmid_curatable table.
 *
 * Replaces the HBase column 'c:y' that {@link edu.mcw.rgd.service.HBaseService} used to
 * read and write: the cluster is now started only once a month to load and tag new
 * papers, so it can no longer back a flag curators set interactively.
 *
 * Only papers a curator has actually marked get a row, and every read is driven by the
 * pmids Solr already put on the current result page, so nothing here scales with the
 * size of the pubmed corpus the Solr index is built from.
 *
 * Created for the AWS migration, replacing the on-premise HBase REST calls.
 */
public class CuratableDAO extends AbstractDAO{

	public static final String CURATABLE = "Y";
	public static final String NOT_CURATABLE = "N";

	/**
	 * Upper bound on a single batch lookup. One curation page is 20 hits (the 'rows'
	 * default of the Solr /browse handler), so this is slack rather than a limit.
	 * A caller that genuinely needs flags for thousands of papers at once wants to
	 * filter on a Solr field instead of asking this table row by row.
	 */
	static final int MAX_BATCH_SIZE = 500;

	/**
	 * rgdcore data source domain holding the OntoMate curation tables.
	 *
	 * Resolved through the generic getDataSource(String) rather than the convenience
	 * method getPostgressDataSource(): the convenience method is absent from some
	 * rgdcore builds -- notably the jar the update_rgdcore task copies out of
	 * rgd-core-library/dist -- while getDataSource(String) is present in all of them.
	 */
//	private static final String DATA_SOURCE_DOMAIN = "solrPostgress";

	private static final String SELECT_SQL = "SELECT pmid, curatable FROM ontomate_pmid_curatable WHERE pmid IN (";

	private static final String UPSERT_SQL =
			"INSERT INTO ontomate_pmid_curatable (pmid, curatable, user_key, modified_date) VALUES (?, ?, ?, now()) " +
			"ON CONFLICT (pmid) DO UPDATE SET curatable = EXCLUDED.curatable, " +
			"user_key = EXCLUDED.user_key, modified_date = EXCLUDED.modified_date";

//	DataSource getDataSource() throws Exception {
//		return DataSourceFactory.getInstance().getDataSource(DATA_SOURCE_DOMAIN);
//	}

	/**
	 * The flag for one paper: 'Y', 'N', or null when no curator has ever marked it.
	 */
	public String getCuratable(String pmid) throws Exception {
		if (pmid == null || pmid.trim().isEmpty()) return null;
		return getCuratable(Collections.singletonList(pmid)).get(pmid.trim());
	}

	/**
	 * The flags for a whole result page in one round trip. Papers nobody has marked are
	 * simply absent from the returned map rather than mapped to a default, so the caller
	 * can tell "curatable" from "never looked at" if it ever needs to.
	 */
	public Map<String, String> getCuratable(Collection<String> pmids) throws Exception {
		final Map<String, String> flags = new HashMap<>();

		List<String> keys = normalize(pmids);
		if (keys.isEmpty()) return flags;

		JdbcTemplate jdbcTemplate = new JdbcTemplate(getDataSource());
		jdbcTemplate.query(buildSelectSql(keys.size()), new RowCallbackHandler() {
			public void processRow(ResultSet rs) throws SQLException {
				flags.put(rs.getString("pmid"), rs.getString("curatable").trim());
			}
		}, keys.toArray());

		return flags;
	}

	/**
	 * Records a curator's decision, inserting or overwriting the paper's single row.
	 *
	 * @param curatable false when the curator ticked the "Not Curatable" checkbox
	 * @param userKey   RGD user key of the curator, for audit only; the flag itself is
	 *                  global, exactly as the HBase column was
	 * @return the stored value, 'Y' or 'N'
	 */
	public String setCuratable(String pmid, boolean curatable, String userKey) throws Exception {
		if (pmid == null || pmid.trim().isEmpty()) {
			throw new IllegalArgumentException("setCuratable requires a pmid");
		}
		String value = curatable ? CURATABLE : NOT_CURATABLE;

		JdbcTemplate jdbcTemplate = new JdbcTemplate(getDataSource());
		jdbcTemplate.update(UPSERT_SQL, pmid.trim(), value, userKey);

		return value;
	}

	/**
	 * The select with one bind placeholder per pmid. Spelled out rather than using a
	 * Postgres array binding so the table can be moved to the default RGD data source
	 * without rewriting the query.
	 */
	static String buildSelectSql(int pmidCount) {
		StringBuilder sql = new StringBuilder(SELECT_SQL);
		for (int i = 0; i < pmidCount; i++) {
			sql.append(i == 0 ? "?" : ",?");
		}
		return sql.append(")").toString();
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
}
