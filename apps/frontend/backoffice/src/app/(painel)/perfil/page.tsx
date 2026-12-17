import type { Metadata } from 'next';

import { ProfileScreen } from './profile-screen';

export const metadata: Metadata = { title: 'Perfil' };

export default function ProfilePage() {
  return (
    <div className="card mb-4">
      <div className="card-body">
        <h1 className="h4">Perfil</h1>
        <ProfileScreen />
      </div>
    </div>
  );
}
