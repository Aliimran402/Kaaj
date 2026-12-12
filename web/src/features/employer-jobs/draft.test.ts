import { describe, expect, it } from 'vitest';
import { draftValues, withLicence, withLine } from './draft';
import { pickupDraft } from './testData';

const CODES = ['driver', 'pickup-driver', 'welder'];

describe('draftValues', () => {
  it('turns the assistant draft into form values', () => {
    expect(draftValues(pickupDraft, true, CODES)).toEqual({
      titleBn: 'পিকআপ ড্রাইভার',
      titleEn: 'Pickup driver',
      descriptionBn: 'টঙ্গীতে ২ জন পিকআপ ড্রাইভার দরকার।',
      descriptionEn: 'We need 2 pickup drivers in Tongi.',
      occupation: 'pickup-driver',
      jobType: 'FULL_TIME',
      shift: 'DAY',
      openings: '2',
      wageMin: '16000',
      wageMax: '20000',
      wagePeriod: 'MONTHLY',
      startTime: '08:00',
      endTime: '18:00',
      areaName: 'Tongi',
      skills: ['Light vehicle driving'],
    });
  });

  it('keeps skills in the employer language and reads the driving licence', () => {
    const values = draftValues({ ...pickupDraft, requiredDocuments: ['DRIVING_PRO_LIGHT'] }, false, CODES);
    expect(values.skills).toEqual(['হালকা যান চালানো']);
    expect(values.licenceClass).toBe('LIGHT');
    expect(values.professionalLicence).toBe(true);
  });

  it('leaves out what the draft does not have, and a category the list does not know', () => {
    const values = draftValues(
      {
        ...pickupDraft,
        occupation: 'astronaut',
        openings: null,
        wageMin: 600,
        wageMax: null,
        wagePeriod: 'DAILY',
        hours: null,
        areaName: null,
        titleEn: 'পিকআপ ড্রাইভার',
      },
      true,
      CODES,
    );
    expect(values.occupation).toBeUndefined();
    expect(values.openings).toBeUndefined();
    expect(values.startTime).toBeUndefined();
    expect(values.areaName).toBeUndefined();
    // One amount is a fixed wage; a title the same in both languages is shown once
    expect(values).toMatchObject({ wageMin: '600', wageMax: '600', wagePeriod: 'DAILY', titleEn: '' });
  });
});

describe('answers to the assistant questions', () => {
  it('adds a line to both descriptions', () => {
    const draft = withLine(pickupDraft, 'সাপ্তাহিক ছুটি: শুক্রবার।', 'Weekly holiday: Friday.');
    expect(draft.descriptionBn).toBe('টঙ্গীতে ২ জন পিকআপ ড্রাইভার দরকার।\nসাপ্তাহিক ছুটি: শুক্রবার।');
    expect(draft.descriptionEn).toBe('We need 2 pickup drivers in Tongi.\nWeekly holiday: Friday.');
    expect(withLine({ ...pickupDraft, descriptionEn: null }, 'ক', 'A').descriptionEn).toBe('A');
  });

  it('sets or removes the driving licence', () => {
    const withOne = withLicence(pickupDraft, 'MEDIUM', true);
    expect(withOne.requiredDocuments).toEqual(['DRIVING_PRO_MEDIUM']);
    expect(withLicence(withOne, 'LIGHT', false).requiredDocuments).toEqual(['DRIVING_LIGHT']);
    expect(withLicence(withOne, null, false).requiredDocuments).toEqual([]);
  });
});
