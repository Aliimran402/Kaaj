import { randomInt } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { areas, sectors } from './jobs/catalog.mjs';
import { promptCredentials, submitJobs } from './jobs/employer.mjs';
import { startServices } from './jobs/services.mjs';

const dhakaDate = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Dhaka' });

const types = [
  ['FULL_TIME', 'Full-time', 'পূর্ণকালীন'],
  ['FULL_TIME', 'Full-time', 'পূর্ণকালীন'],
  ['PART_TIME', 'Part-time', 'খণ্ডকালীন'],
  ['TEMPORARY', 'Temporary', 'অস্থায়ী'],
];

function shuffled(values) {
  const result = [...values];
  for (let i = result.length - 1; i > 0; i--) {
    const j = randomInt(i + 1);
    [result[i], result[j]] = [result[j], result[i]];
  }
  return result;
}

function schedule(shift) {
  const start = shift === 'NIGHT' ? randomInt(20, 23) : randomInt(7, 11);
  const end = (start + (shift === 'FLEXIBLE' ? 4 : 8)) % 24;
  return [start, end].map(hour => String(hour).padStart(2, '0') + ':00').join('-');
}

function post(sector, role, slot, [place, placeBn, latitude, longitude], now) {
  const [type, label, labelBn] = types[slot];
  const shift = slot === 0 && sector.night ? 'NIGHT' : type === 'PART_TIME' ? 'FLEXIBLE' : 'DAY';
  const hours = schedule(shift);
  const daily = type === 'TEMPORARY';
  const base = role.pay + randomInt(-2, 5) * 500;
  const minimum = daily ? Math.round(base / 26 / 50) * 50 : type === 'PART_TIME' ? base / 2 : base;
  const maximum = minimum + randomInt(2, 6) * (daily ? 50 : 1000);
  const openings = randomInt(1, 7);
  const bangla = value => String(value).replace(/\d/g, digit => '০১২৩৪৫৬৭৮৯'[digit]);
  const deadline = dhakaDate.format(now + randomInt(7, 31) * 86_400_000);

  return {
    occupation: role.code,
    titleEn: `${role.en} — ${place}`,
    titleBn: `${role.bn} — ${placeBn}`,
    descriptionEn: `${role.dutiesEn} ${label} work in ${place}. Hours: ${hours}. Openings: ${openings}.`,
    descriptionBn: `${role.dutiesBn} কাজের স্থান: ${placeBn}। ${labelBn} কাজ। সময়: ${bangla(hours)}। পদসংখ্যা: ${bangla(openings)}।`,
    jobType: type, shift, hours, openings,
    wageMin: minimum, wageMax: maximum, wagePeriod: daily ? 'DAILY' : 'MONTHLY',
    areaName: `${place} / ${placeBn}`, latitude, longitude, remote: false,
    minExperienceYears: randomInt(role.document ? 1 : 0, 5),
    skills: role.skills,
    requiredDocuments: role.document ? [role.document] : [],
    deadline,
  };
}

export function generateJobs(now = Date.now()) {
  const locations = shuffled(areas);
  const jobs = sectors.flatMap(sector => {
    const roles = shuffled(sector.roles);
    return types.map((_, slot) => post(sector, roles[slot], slot, locations.pop(), now));
  });
  return shuffled(jobs);
}

// Node 24.0 and 24.1 predate import.meta.main.
if (import.meta.main ?? (process.argv[1] === fileURLToPath(import.meta.url))) {
  try {
    const { api, frontend } = await startServices();
    console.log('Sign in to submit 20 bilingual job posts to your Kaaj employer account.');
    const jobs = await submitJobs(api, await promptCredentials(), generateJobs);
    console.table(jobs, ['titleEn', 'titleBn', 'status']);
    const counts = Object.groupBy(jobs, job => job.status);
    console.log(`Created ${jobs.length} jobs for ${jobs[0].employer.name}.`);
    for (const [status, group] of Object.entries(counts)) console.log(`${status}: ${group.length}`);
    if (jobs.some(job => job.awaitingVerification)) console.log('Drafts will be submitted after employer verification.');
    console.log(`View your posts at ${frontend}/employer/jobs`);
  } catch (error) {
    console.error(error.message);
    process.exitCode = 1;
  }
}
