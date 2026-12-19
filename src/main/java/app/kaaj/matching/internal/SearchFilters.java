package app.kaaj.matching.internal;

import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WorkShift;

/**
 * What a search looks for; every part is optional, and with none of them every live post is a result.
 *
 * @param keywords       the words of the search box; a post must match each one
 * @param occupation     one Taxonomy code ("driver"): the category filter
 * @param origin         the point distances are measured from; without one, results have no distance
 * @param radiusKm       only posts this close to {@code origin}, and remote posts; needs an origin
 * @param wageMonthlyMin monthly target, using the lower end of the advertised range when guaranteed
 * @param jobType        only this job type
 * @param shift          only this shift; DAY and NIGHT also take FLEXIBLE posts, where the worker chooses the shift
 */
record SearchFilters(Keywords keywords, String occupation, Origin origin, Integer radiusKm, Integer wageMonthlyMin,
                     JobType jobType, WorkShift shift, String area, boolean guaranteed) {

    SearchFilters(Keywords keywords, String occupation, Origin origin, Integer radiusKm, Integer wageMonthlyMin,
                  JobType jobType, WorkShift shift) {
        this(keywords, occupation, origin, radiusKm, wageMonthlyMin, jobType, shift, null, false);
    }

    SearchFilters {
        keywords = keywords == null ? Keywords.NONE : keywords;
        if (radiusKm != null && origin == null) throw new IllegalArgumentException("a distance needs a point");
    }

    /** No filters at all: every live post. */
    static SearchFilters none() {
        return new SearchFilters(Keywords.NONE, null, null, null, null, null, null);
    }
}
