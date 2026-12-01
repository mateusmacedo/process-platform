import type { Metadata } from 'next';

import { TaskInbox } from './task-inbox';

export const metadata: Metadata = { title: 'Tarefas' };

export default function ProcessTasksPage() {
  return (
    <div className="card mb-4 page-fill">
      <div className="card-body process-page__body">
        <h1 className="h4 mb-2">Tarefas</h1>
        <TaskInbox />
      </div>
    </div>
  );
}
