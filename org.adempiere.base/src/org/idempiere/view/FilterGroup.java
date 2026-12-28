/***********************************************************************
 * This file is part of iDempiere ERP Open Source                      *
 * http://www.idempiere.org                                            *
 *                                                                     *
 * Copyright (C) Contributors                                          *
 *                                                                     *
 * This program is free software; you can redistribute it and/or       *
 * modify it under the terms of the GNU General Public License         *
 * as published by the Free Software Foundation; either version 2      *
 * of the License, or (at your option) any later version.              *
 *                                                                     *
 * This program is distributed in the hope that it will be useful,     *
 * but WITHOUT ANY WARRANTY; without even the implied warranty of      *
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the        *
 * GNU General Public License for more details.                        *
 *                                                                     *
 * You should have received a copy of the GNU General Public License   *
 * along with this program; if not, write to the Free Software         *
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston,          *
 * MA 02110-1301, USA.                                                 *
 *                                                                     *
 * Contributors:                                                       *
 * - hengsin                                                           *
 **********************************************************************/
package org.idempiere.view;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Boolean group node representing nested AND ({@link MatchMode#ALL})
 * or OR ({@link MatchMode#ANY}) filter criteria.
 */
public class FilterGroup implements Serializable {

	private static final long serialVersionUID = 1L;

	public enum MatchMode {
		ALL,
		ANY
	}

	private MatchMode matchMode = MatchMode.ALL;
	private List<FilterPredicate> predicates = new ArrayList<>();
	private List<FilterGroup> groups = new ArrayList<>();

	public FilterGroup() {
	}

	public FilterGroup(MatchMode matchMode) {
		this.matchMode = matchMode != null ? matchMode : MatchMode.ALL;
	}

	public MatchMode getMatchMode() {
		return matchMode != null ? matchMode : MatchMode.ALL;
	}

	public void setMatchMode(MatchMode matchMode) {
		this.matchMode = matchMode != null ? matchMode : MatchMode.ALL;
	}

	public List<FilterPredicate> getPredicates() {
		if (predicates == null)
			predicates = new ArrayList<>();
		return predicates;
	}

	public void setPredicates(List<FilterPredicate> predicates) {
		this.predicates = predicates != null ? predicates : new ArrayList<>();
	}

	public List<FilterGroup> getGroups() {
		if (groups == null)
			groups = new ArrayList<>();
		return groups;
	}

	public void setGroups(List<FilterGroup> groups) {
		this.groups = groups != null ? groups : new ArrayList<>();
	}

	public void addPredicate(FilterPredicate predicate) {
		if (predicate != null)
			getPredicates().add(predicate);
	}

	public void addGroup(FilterGroup group) {
		if (group != null)
			getGroups().add(group);
	}

	public boolean isEmpty() {
		if (!getPredicates().isEmpty())
			return false;
		for (FilterGroup child : getGroups()) {
			if (!child.isEmpty())
				return false;
		}
		return true;
	}

	public int countPredicates() {
		int count = getPredicates().size();
		for (FilterGroup child : getGroups()) {
			count += child.countPredicates();
		}
		return count;
	}

	/**
	 * Remove predicate by ID recursively across this group and child groups.
	 * @param predicateId
	 * @return true if removed
	 */
	public boolean removePredicateById(String predicateId) {
		if (predicateId == null)
			return false;
		if (getPredicates().removeIf(p -> predicateId.equals(p.getId())))
			return true;
		for (FilterGroup child : getGroups()) {
			if (child.removePredicateById(predicateId))
				return true;
		}
		return false;
	}

	/**
	 * Deep copy this filter tree.
	 * @return copied FilterGroup
	 */
	public FilterGroup copy() {
		FilterGroup copy = new FilterGroup(getMatchMode());
		for (FilterPredicate p : getPredicates()) {
			copy.addPredicate(p.copy());
		}
		for (FilterGroup g : getGroups()) {
			copy.addGroup(g.copy());
		}
		return copy;
	}
}
