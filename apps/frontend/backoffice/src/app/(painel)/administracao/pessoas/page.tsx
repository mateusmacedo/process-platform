import type { Metadata } from 'next';

import { PeopleScreen } from './people-screen';

export const metadata: Metadata = { title: 'Pessoas' };

export default function PeoplePage() {
  return (
    <div className="card mb-4">
      <div className="card-body">
        <h1 className="h4">Pessoas</h1>
        <PeopleScreen />
      </div>
    </div>
  );
}
