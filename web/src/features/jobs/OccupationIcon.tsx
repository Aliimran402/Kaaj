import {
  BriefcaseBusiness, BrushCleaning, Car, ChefHat, Factory, HardHat, HeartHandshake, Package,
  PaintRoller, Scissors, ShieldCheck, ShoppingBag, Sprout, Truck, Wrench, Zap, type LucideIcon,
} from 'lucide-react';

// Group related trades visually. The actual title and category still come from the post.
const trades: { codes: string[]; icon: LucideIcon; color: string }[] = [
  { codes: ['cleaner', 'domestic-worker'], icon: BrushCleaning, color: 'bg-teal-50 text-teal-700' },
  { codes: ['cook', 'kitchen-helper', 'waiter'], icon: ChefHat, color: 'bg-orange-50 text-orange-700' },
  { codes: ['electrician'], icon: Zap, color: 'bg-amber-50 text-amber-700' },
  { codes: ['driver', 'car-driver'], icon: Car, color: 'bg-brand-soft text-brand' },
  { codes: ['pickup-driver', 'bus-driver', 'delivery-rider', 'delivery-man'], icon: Truck, color: 'bg-brand-soft text-brand' },
  { codes: ['sewing-operator', 'garment-helper', 'tailor', 'beautician'], icon: Scissors, color: 'bg-teal-50 text-teal-700' },
  { codes: ['quality-inspector', 'machine-operator', 'factory-worker'], icon: Factory, color: 'bg-brand-soft text-brand' },
  { codes: ['security-guard'], icon: ShieldCheck, color: 'bg-brand-soft text-brand' },
  { codes: ['plumber', 'welder', 'motor-mechanic', 'ac-technician'], icon: Wrench, color: 'bg-brand-soft text-brand' },
  { codes: ['carpenter', 'mason', 'construction-worker'], icon: HardHat, color: 'bg-amber-50 text-amber-700' },
  { codes: ['painter'], icon: PaintRoller, color: 'bg-orange-50 text-orange-700' },
  { codes: ['caregiver'], icon: HeartHandshake, color: 'bg-teal-50 text-teal-700' },
  { codes: ['salesperson', 'cashier'], icon: ShoppingBag, color: 'bg-brand-soft text-brand' },
  { codes: ['warehouse-helper', 'loader'], icon: Package, color: 'bg-orange-50 text-orange-700' },
  { codes: ['gardener', 'farm-worker'], icon: Sprout, color: 'bg-teal-50 text-teal-700' },
];

export function OccupationIcon({ code, compact }: { code: string | null; compact?: boolean }) {
  const trade = code && trades.find(({ codes }) => codes.includes(code));
  const Icon = trade ? trade.icon : BriefcaseBusiness;
  const size = compact ? 'grid size-10 [grid-area:action]' : 'hidden size-11 @min-[22rem]:grid @min-[36rem]:size-13';
  return (
    <span
      aria-hidden
      className={`shrink-0 place-items-center rounded-xl ${size} ${trade ? trade.color : 'bg-brand-soft text-brand'}`}
    >
      <Icon className={compact ? 'size-[1.375rem]' : 'size-6 @min-[36rem]:size-7'} strokeWidth={1.75} />
    </span>
  );
}
