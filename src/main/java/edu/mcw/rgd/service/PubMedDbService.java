package edu.mcw.rgd.service;

import java.util.Collection;
import java.util.Map;

import edu.mcw.rgd.dao.CuratableDAO;
import edu.mcw.rgd.model.CuratableCondition;

public class PubMedDbService {

	private static final CuratableDAO curatableDAO = new CuratableDAO();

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

	public static String getVisitedFromHbase(CuratableCondition curCond) {
		try {
			return HBaseService.getHbaseField(curCond.getPmId(), "c:z"); 
		} catch (Exception e) {
			e.printStackTrace();
		}
		return "";
	}
	
	public static void setVisitedToHbase(CuratableCondition curCond) {
		if (curCond.getAction().equals("close")) return; 
		HBaseService.logActionToHbase(curCond, "c:z");
	}
	
	public static void setCuratedToHbase(CuratableCondition curCond) {
		HBaseService.logActionToHbase(curCond, "c:c");
	}
	
	public static void setFetchedToHbase(CuratableCondition curCond) {
		HBaseService.logActionToHbase(curCond, "c:f");
	}
	
	public static void setOpenPubmedToHbase(CuratableCondition curCond) {
		HBaseService.logActionToHbase(curCond, "c:p");
	}
	
	public static void setOpenFullTextToHbase(CuratableCondition curCond) {
		HBaseService.logActionToHbase(curCond, "c:q");
	}

	public static void setSkynetVisitedToHbase(CuratableCondition curCond) {
		if (curCond.getAction().equals("close")) return; 
		HBaseService.logActionToHbase(curCond, "s:z");
	}
	
	public static void setSkynetFetchedToHbase(CuratableCondition curCond) {
		HBaseService.logActionToHbase(curCond, "s:f");
	}
	
	public static void setSkynetOpenPubmedToHbase(CuratableCondition curCond) {
		HBaseService.logActionToHbase(curCond, "s:p");
	}
	
	public static void setSkynetOpenFullTextToHbase(CuratableCondition curCond) {
		HBaseService.logActionToHbase(curCond, "s:q");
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
