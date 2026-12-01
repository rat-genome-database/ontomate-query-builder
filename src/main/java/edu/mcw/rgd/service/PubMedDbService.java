package edu.mcw.rgd.service;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Map;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import edu.mcw.rgd.dao.CuratableDAO;
import edu.mcw.rgd.dao.CurationActionLogDAO;
import edu.mcw.rgd.model.CuratableCondition;
import edu.mcw.rgd.model.CurationAction;

public class PubMedDbService {

	private static final CuratableDAO curatableDAO = new CuratableDAO();
	private static final CurationActionLogDAO actionLogDAO = new CurationActionLogDAO();

	/**
	 * Format of the "Read by" display the curation pages used to parse out of a single
	 * HBase cell. Kept for the /getAbstractVisited endpoint, which still answers in it.
	 */
	private static final String LEGACY_DATE_FORMAT = "yyyy/MM/dd HH:mm:ss";

	/**
	 * A client whose actions were deliberately left out of the HBase log. Carried over
	 * so the new log stays comparable with the old one.
	 */
	private static final String IGNORED_REMOTE_ADDRESS = "141.106.161.149";

	/** The userKey the curation pages send for a visitor who is not logged in. */
	private static final String ANONYMOUS_USER_KEY = "0";

	/**
	 * The "Not Curatable" flag for one paper: 'Y', 'N', or null when no curator has
	 * ever marked it.
	 *
	 * Reads ontomate_pmid_curatable instead of the HBase column 'c:y'. Unlike the HBase
	 * version this no longer logs a "fetched" action as a side effect of a GET.
	 */
	public static String getCuratable(CuratableCondition curCond) throws Exception {
		return curatableDAO.getCuratable(curCond.getPmId());
	}

	/**
	 * The flags for a whole result page in one round trip: pmid -> 'Y'/'N', with papers
	 * nobody has marked absent from the map.
	 */
	public static Map<String, String> getCuratableBatch(Collection<String> pmids) throws Exception {
		return curatableDAO.getCuratable(pmids);
	}

	/**
	 * Records a curator's decision and returns the stored value, 'Y' or 'N'.
	 *
	 * Exceptions propagate on purpose: the HBase version swallowed them and returned
	 * null, so a failed write looked identical to a successful one and the curator's
	 * click was silently lost.
	 */
	public static String setCuratable(String pmid, Boolean value, String userKey) throws Exception {
		return curatableDAO.setCuratable(pmid, Boolean.TRUE.equals(value), userKey);
	}

	/**
	 * Who last opened this paper's abstract, in the "userKey|userFullName|timestamp"
	 * shape the HBase cell held, or "" if nobody has.
	 */
	public static String getVisitedFromHbase(CuratableCondition curCond) {
		try {
			CurationAction action = actionLogDAO.getLatestAction(curCond.getPmId(),
					CurationActionLogDAO.SOURCE_CURATION, CurationActionLogDAO.ACTION_VISITED);
			return toLegacyString(action);
		} catch (Exception e) {
			e.printStackTrace();
		}
		return "";
	}

	/**
	 * Who last opened the abstract of each paper on a result page, in one round trip.
	 */
	public static Map<String, CurationAction> getVisitedBatch(Collection<String> pmids) throws Exception {
		return actionLogDAO.getLatestActions(pmids, CurationActionLogDAO.SOURCE_CURATION,
				CurationActionLogDAO.ACTION_VISITED);
	}

	/**
	 * Packs an action back into the single pipe separated string the HBase cell held, so
	 * the /getAbstractVisited endpoint keeps answering in its original format.
	 */
	static String toLegacyString(CurationAction action) {
		if (action == null) return "";

		DateFormat dateFormat = new SimpleDateFormat(LEGACY_DATE_FORMAT);
		return action.getUserKey() + "|"
				+ (action.getUserFullName() == null ? "" : action.getUserFullName()) + "|"
				+ (action.getActionDate() == null ? "" : dateFormat.format(action.getActionDate()));
	}

	public static void setVisitedToHbase(CuratableCondition curCond) {
		// Closing the abstract again is not a visit; only opening it is.
		if ("close".equals(curCond.getAction())) return;
		logAction(curCond, CurationActionLogDAO.SOURCE_CURATION, CurationActionLogDAO.ACTION_VISITED, null);
	}

	public static void setCuratedToHbase(CuratableCondition curCond) {
		logAction(curCond, CurationActionLogDAO.SOURCE_CURATION, CurationActionLogDAO.ACTION_BASKET, null);
	}

	/**
	 * Records an ontology term being put in the basket, keeping the accession alongside
	 * the paper. The HBase log had no column for this, so /addTermToBasket did nothing
	 * at all; the curation pages called it anyway.
	 */
	public static void setTermCuratedToHbase(CuratableCondition curCond) {
		logAction(curCond, CurationActionLogDAO.SOURCE_CURATION, CurationActionLogDAO.ACTION_TERM,
				curCond.getOntoId());
	}

	public static void setFetchedToHbase(CuratableCondition curCond) {
		logAction(curCond, CurationActionLogDAO.SOURCE_CURATION, CurationActionLogDAO.ACTION_FETCHED, null);
	}

	public static void setOpenPubmedToHbase(CuratableCondition curCond) {
		logAction(curCond, CurationActionLogDAO.SOURCE_CURATION, CurationActionLogDAO.ACTION_PUBMED, null);
	}

	public static void setOpenFullTextToHbase(CuratableCondition curCond) {
		logAction(curCond, CurationActionLogDAO.SOURCE_CURATION, CurationActionLogDAO.ACTION_FULLTEXT, null);
	}

	public static void setSkynetVisitedToHbase(CuratableCondition curCond) {
		if ("close".equals(curCond.getAction())) return;
		logAction(curCond, CurationActionLogDAO.SOURCE_SKYNET, CurationActionLogDAO.ACTION_VISITED, null);
	}

	public static void setSkynetFetchedToHbase(CuratableCondition curCond) {
		logAction(curCond, CurationActionLogDAO.SOURCE_SKYNET, CurationActionLogDAO.ACTION_FETCHED, null);
	}

	public static void setSkynetOpenPubmedToHbase(CuratableCondition curCond) {
		logAction(curCond, CurationActionLogDAO.SOURCE_SKYNET, CurationActionLogDAO.ACTION_PUBMED, null);
	}

	public static void setSkynetOpenFullTextToHbase(CuratableCondition curCond) {
		logAction(curCond, CurationActionLogDAO.SOURCE_SKYNET, CurationActionLogDAO.ACTION_FULLTEXT, null);
	}

	/**
	 * Appends one row to the action log, or does nothing if the actor cannot be
	 * identified.
	 *
	 * Failures are logged and swallowed rather than propagated: this is a record of what
	 * a curator did, and losing a row must not stop the abstract from opening or the
	 * paper from reaching the basket. The flag in setCuratable is the opposite case and
	 * does report failure.
	 */
	private static void logAction(CuratableCondition curCond, String source, String action, String detail) {
		String userKey = resolveUserKey(curCond);
		if (userKey == null) return;

		try {
			actionLogDAO.logAction(curCond.getPmId(), source, action, userKey,
					curCond.getUserFullName(), detail);
		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	/**
	 * Who to attribute an action to, or null when it should not be logged at all.
	 *
	 * These are the rules the HBase logging used: an action with no user key is dropped,
	 * and an anonymous visitor is recorded by client IP except for one address that was
	 * excluded outright.
	 */
	static String resolveUserKey(CuratableCondition curCond) {
		String userKey = curCond.getUserKey();
		if (userKey == null || userKey.trim().isEmpty()) return null;

		userKey = userKey.trim();
		if (!userKey.equals(ANONYMOUS_USER_KEY)) return userKey;

		String remoteAddress = getRemoteAddress();
		if (remoteAddress == null || remoteAddress.equals(IGNORED_REMOTE_ADDRESS)) return null;
		return remoteAddress;
	}

	/** The calling client's address, or null when there is no request in scope. */
	private static String getRemoteAddress() {
		try {
			return ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes())
					.getRequest().getRemoteAddr();
		} catch (IllegalStateException e) {
			return null;
		}
	}

	public static String getSkynetCuratableFromHbase(CuratableCondition curCond) {
		setSkynetFetchedToHbase(curCond);

		try {
			String curatable = HBaseService.getHbaseField(curCond.getPmId(), "s:y");
			return curatable;
		} catch (Exception e) {
			e.printStackTrace();
		}
		return null;
	}

	public static String setSkynetCuratableToHbase(String Pmid, Boolean value) {

		try {
			String hbaesValue = value ? "Y" : "N";
			HBaseService.setHbaseField(Pmid, "s:y", hbaesValue);
			return hbaesValue;
		} catch (Exception e) {
			e.printStackTrace();
		}
		return null;
	}

}
