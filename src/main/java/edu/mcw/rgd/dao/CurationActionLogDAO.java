package edu.mcw.rgd.dao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import edu.mcw.rgd.model.CurationAction;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;

/**
 * Records what curators do to a paper on the curation and skygen pages, and reads back
 * who last did it, backed by the ontomate_curation_action_log table.
 *
 * Replaces the HBase action columns 'c:z', 'c:c', 'c:f', 'c:p', 'c:q' and their 's:'
 * skynet counterparts, which were written through HBaseService.logActionToHbase.  That
 * method had its write commented out, so every one of these actions had silently been a
 * no-op; the AJAX calls the velocity pages fire still reached the server and did nothing.
 *
 * HBase kept one cell per paper per action and overwrote it, so only the most recent
 * actor survived.  This table is append-only and the pages read the newest row, which
 * gives the same display plus a real history.
 */
public class CurationActionLogDAO extends AbstractDAO {

	/** Which set of pages an action came from. */
	public static final String SOURCE_CURATION = "curation";
	public static final String SOURCE_SKYNET = "skynet";

	/** Abstract opened on a result row; was HBase 'c:z' / 's:z'. */
	public static final String ACTION_VISITED = "visited";
	/** Paper added to the curation basket; was HBase 'c:c'. */
	public static final String ACTION_BASKET = "basket";
	/** Ontology term added to the curation basket; never logged under HBase. */
	public static final String ACTION_TERM = "term";
	/** Paper's flag read; was HBase 'c:f' / 's:f'. */
	public static final String ACTION_FETCHED = "fetched";
	/** NCBI page opened; was HBase 'c:p' / 's:p'. */
	public static final String ACTION_PUBMED = "pubmed";
	/** Full text opened; was HBase 'c:q' / 's:q'. */
	public static final String ACTION_FULLTEXT = "fulltext";

	/**
	 * action_date is left to the column default, which keeps the clock the database's
	 * rather than each web server's.
	 */
	private static final String INSERT_SQL =
			"INSERT INTO ontomate_curation_action_log " +
			"(pmid, source, action, user_key, user_full_name, detail) VALUES (?, ?, ?, ?, ?, ?)";

	/**
	 * The newest row per paper. DISTINCT ON walks the ontomate_cur_action_log_idx index
	 * in its declared order and stops at the first row of each pmid, so the rows a busy
	 * paper has accumulated cost nothing to skip.
	 */
	private static final String LATEST_SQL_HEAD =
			"SELECT DISTINCT ON (pmid) pmid, user_key, user_full_name, detail, action_date " +
			"FROM ontomate_curation_action_log WHERE source = ? AND action = ? AND pmid IN (";

	private static final String LATEST_SQL_TAIL = ") ORDER BY pmid, action_date DESC";

	/**
	 * Appends one action.
	 *
	 * @param userFullName display name, may be null
	 * @param detail       action specific extra, may be null
	 */
	public void logAction(String pmid, String source, String action, String userKey,
			String userFullName, String detail) throws Exception {
		if (pmid == null || pmid.trim().isEmpty()) {
			throw new IllegalArgumentException("logAction requires a pmid");
		}
		if (userKey == null || userKey.trim().isEmpty()) {
			throw new IllegalArgumentException("logAction requires a user key");
		}

		JdbcTemplate jdbcTemplate = new JdbcTemplate(getDataSource());
		jdbcTemplate.update(INSERT_SQL, pmid.trim(), source, action, userKey.trim(),
				userFullName, detail);
	}

	/**
	 * Who last performed this action on one paper, or null if nobody ever has.
	 */
	public CurationAction getLatestAction(String pmid, String source, String action) throws Exception {
		if (pmid == null || pmid.trim().isEmpty()) return null;
		return getLatestActions(Collections.singletonList(pmid), source, action).get(pmid.trim());
	}

	/**
	 * Who last performed this action on each of a page's papers, in one round trip:
	 * pmid -> action, with papers nobody has touched absent from the map.
	 */
	public Map<String, CurationAction> getLatestActions(Collection<String> pmids, String source,
			String action) throws Exception {
		final Map<String, CurationAction> actions = new HashMap<>();

		List<String> keys = PmidBatch.normalize(pmids);
		if (keys.isEmpty()) return actions;

		Object[] args = new Object[keys.size() + 2];
		args[0] = source;
		args[1] = action;
		for (int i = 0; i < keys.size(); i++) {
			args[i + 2] = keys.get(i);
		}

		JdbcTemplate jdbcTemplate = new JdbcTemplate(getDataSource());
		jdbcTemplate.query(buildLatestSql(keys.size()), new RowCallbackHandler() {
			public void processRow(ResultSet rs) throws SQLException {
				CurationAction curationAction = new CurationAction();
				curationAction.setPmid(rs.getString("pmid"));
				curationAction.setUserKey(rs.getString("user_key"));
				curationAction.setUserFullName(rs.getString("user_full_name"));
				curationAction.setDetail(rs.getString("detail"));

				Timestamp actionDate = rs.getTimestamp("action_date");
				curationAction.setActionDate(actionDate == null ? null : new Date(actionDate.getTime()));

				actions.put(curationAction.getPmid(), curationAction);
			}
		}, args);

		return actions;
	}

	static String buildLatestSql(int pmidCount) {
		return LATEST_SQL_HEAD + PmidBatch.placeholders(pmidCount) + LATEST_SQL_TAIL;
	}
}
