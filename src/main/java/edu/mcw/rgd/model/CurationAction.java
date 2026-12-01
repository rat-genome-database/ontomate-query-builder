package edu.mcw.rgd.model;

import java.util.Date;

/**
 * One curator action on one paper, as recorded in ontomate_curation_action_log:
 * who did it, their display name, and when.
 *
 * Replaces the "userKey|userFullName|timestamp" string the HBase action columns
 * packed into a single cell.
 */
public class CurationAction {

	private String pmid;
	private String userKey;
	private String userFullName;
	private String detail;
	private Date actionDate;

	public String getPmid() {
		return pmid;
	}

	public void setPmid(String pmid) {
		this.pmid = pmid;
	}

	public String getUserKey() {
		return userKey;
	}

	public void setUserKey(String userKey) {
		this.userKey = userKey;
	}

	public String getUserFullName() {
		return userFullName;
	}

	public void setUserFullName(String userFullName) {
		this.userFullName = userFullName;
	}

	/** Action-specific extra, currently the term accession on a term-basket action. */
	public String getDetail() {
		return detail;
	}

	public void setDetail(String detail) {
		this.detail = detail;
	}

	public Date getActionDate() {
		return actionDate;
	}

	public void setActionDate(Date actionDate) {
		this.actionDate = actionDate;
	}
}
