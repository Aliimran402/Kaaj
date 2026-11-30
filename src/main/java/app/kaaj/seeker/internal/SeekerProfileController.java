package app.kaaj.seeker.internal;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;

import app.kaaj.identity.CurrentUser;
import app.kaaj.seeker.EducationLevel;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.Language;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.seeker.internal.SeekerViews.ProfileView;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.FileStore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Controller: the job seeker's own profile. Only SEEKER accounts reach /api/v1/seeker/** (SecurityConfig), and every
 * call works on the signed-in user's own profile: there is no profile id in the URL to change.
 */
@RestController
@RequestMapping(SeekerProfileController.PATH)
class SeekerProfileController {
    static final String PATH = "/api/v1/seeker/profile";

    /** Bangladeshi mobile numbers: 01XXXXXXXXX or +8801XXXXXXXXX, spaces and dashes allowed (as for employers). */
    static final String BD_MOBILE = "^(\\+?880[-\\s]?|0)1[3-9](?:[-\\s]?\\d){8}$";
    static final String MONTH = "^\\d{4}-(0[1-9]|1[0-2])$";

    /** The whole form. Lists may be left out (= empty); a field left out or null is cleared. */
    record ProfileRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Pattern(regexp = BD_MOBILE) String phone,
            @NotBlank @Size(max = 120) String homeArea,
            @DecimalMin("-90") @DecimalMax("90") Double homeLatitude,
            @DecimalMin("-180") @DecimalMax("180") Double homeLongitude,
            Set<Language> languages,
            @NotBlank @Size(max = 60) String primaryOccupation,
            @Size(max = SeekerProfile.MAX_OTHER_OCCUPATIONS) List<@NotBlank @Size(max = 60) String> otherOccupations,
            @Size(max = SeekerProfile.MAX_SKILLS) List<@NotBlank @Size(max = 60) String> skills,
            @Min(0) @Max(60) Integer experienceYears,
            EducationLevel educationLevel,
            @Size(max = 120) String institution,
            @Size(max = 120) String preferredArea,
            @Positive @Max(10_000_000) Integer expectedWageMin,
            @Positive @Max(10_000_000) Integer expectedWageMax,
            WagePeriod wagePeriod,
            JobType jobType,
            Set<WorkShift> shifts,
            Boolean openToWork,
            @Size(max = SeekerProfile.MAX_EXPERIENCES) List<@Valid @NotNull ExperienceRequest> experiences) {

        SeekerProfile.Details toDetails() {
            return new SeekerProfile.Details(fullName, phone, homeArea, homeLatitude, homeLongitude, orEmpty(languages),
                    primaryOccupation, orEmpty(otherOccupations), orEmpty(skills), experienceYears, educationLevel,
                    institution, preferredArea, expectedWageMin, expectedWageMax, wagePeriod, jobType, orEmpty(shifts),
                    openToWork == null || openToWork,
                    orEmpty(experiences).stream().map(ExperienceRequest::toJob).toList());
        }
    }

    /** A past or current job. Months as "2020-01"; no {@code endMonth} means "I work here now". */
    record ExperienceRequest(
            @NotBlank @Size(max = 80) String jobTitle,
            @Size(max = 120) String employerName,
            @Size(max = 120) String place,
            @NotBlank @Pattern(regexp = MONTH) String startMonth,
            @Pattern(regexp = MONTH) String endMonth,
            @Size(max = 500) String description) {

        SeekerProfile.Job toJob() {
            YearMonth end = endMonth == null || endMonth.isBlank() ? null : YearMonth.parse(endMonth);
            return new SeekerProfile.Job(jobTitle, employerName, place, YearMonth.parse(startMonth), end, description);
        }
    }

    private final SeekerProfileService profiles;
    private final CurrentUser currentUser;

    SeekerProfileController(SeekerProfileService profiles, CurrentUser currentUser) {
        this.profiles = profiles;
        this.currentUser = currentUser;
    }

    /** 404 seeker.profile.missing until the seeker saves the form the first time. */
    @GetMapping
    ProfileView get() {
        return profiles.findOwn(currentUser.id())
                .map(ProfileView::of)
                .orElseThrow(() -> ApiException.notFound("seeker.profile.missing"));
    }

    /** Creates the profile the first time and replaces it after that. */
    @PutMapping
    ProfileView save(@Valid @RequestBody ProfileRequest body) {
        return ProfileView.of(profiles.save(currentUser.id(), body.toDetails()));
    }

    /** A JPEG or PNG photo up to 3 MB; replaces the old one. */
    @PostMapping(path = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ProfileView uploadPhoto(@RequestParam("file") MultipartFile file) {
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the upload", e);
        }
        return ProfileView.of(profiles.uploadPhoto(currentUser.id(), content, file.getOriginalFilename()));
    }

    @DeleteMapping("/photo")
    ProfileView removePhoto() {
        return ProfileView.of(profiles.removePhoto(currentUser.id()));
    }

    /** The seeker's own photo. Its URL (ProfileView.photoUrl) changes with the photo, so a day's caching is safe. */
    @GetMapping("/photo")
    ResponseEntity<byte[]> photo() {
        FileStore.FileContent photo = profiles.photo(currentUser.id());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.mediaType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .body(photo.bytes());
    }

    private static <T> List<T> orEmpty(List<T> list) { return list == null ? List.of() : list; }

    private static <T> Set<T> orEmpty(Set<T> set) { return set == null ? Set.of() : set; }
}
