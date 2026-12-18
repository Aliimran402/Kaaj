import { expect, it } from 'vitest';
import { offerDetails } from './details';

it('copies the actual pay, charges and deadlines without converting dates or amounts', () => {
  expect(offerDetails('বেতন ১৫,০০০ টাকা। কিটের জন্য ২,৫০০ টাকা। আজই নিশ্চিত করুন।')).toEqual({
    pay: 'বেতন ১৫,০০০ টাকা', cost: 'কিটের জন্য ২,৫০০ টাকা', deadline: 'আজই নিশ্চিত করুন',
  });
  expect(offerDetails('Salary Tk. 25,000, uniform fee Tk 650. Apply by Friday.')).toEqual({
    pay: 'Salary Tk. 25,000', cost: 'uniform fee Tk 650', deadline: 'Apply by Friday',
  });
  expect(offerDetails('Beton 20 hajar taka. Ajkei 800 taka pathan.')).toMatchObject({
    pay: 'Beton 20 hajar taka', cost: 'Ajkei 800 taka pathan',
  });
  expect(offerDetails('20 drivers. Shift 9 to 5.')).toEqual({ pay: undefined, cost: undefined, deadline: undefined });
});
