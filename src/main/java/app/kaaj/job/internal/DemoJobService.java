package app.kaaj.job.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Profile("dev")
@Service
class DemoJobService {
    private final JobService jobs;
    private final JobRepository repository;

    DemoJobService(JobService jobs, JobRepository repository) {
        this.jobs = jobs;
        this.repository = repository;
    }

    @Transactional
    List<Job> submit(UUID owner, List<Job.Details> posts) {
        repository.lockDemoBatch();
        List<Job> result = new ArrayList<>();
        for (Job.Details post : posts) {
            result.add(jobs.create(owner, unique(post), true, null));
        }
        return result;
    }

    private Job.Details unique(Job.Details input) {
        Job.Details details = input;
        int team = 1;
        while (repository.existsByTitleEnOrTitleBn(details.titleEn(), details.titleBn())) {
            team++;
            String english = "Team " + team;
            String bangla = String.format(Locale.forLanguageTag("bn-BD"), "দল %d", team);
            details = new Job.Details(input.titleBn() + " (" + bangla + ")", input.titleEn() + " (" + english + ")",
                    bangla + ": " + input.descriptionBn(), english + ": " + input.descriptionEn(), input.occupationCode(),
                    input.jobType(), input.shift(), input.hours(), input.openings(), input.wageMin(), input.wageMax(),
                    input.wagePeriod(), input.latitude(), input.longitude(), input.areaName(), input.remote(),
                    input.minExperienceYears(), input.skills(), input.requiredDocuments(), input.deadline());
        }
        return details;
    }
}
