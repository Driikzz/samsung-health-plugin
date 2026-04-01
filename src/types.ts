export interface StepHistoryEntry {
  /** Date in "YYYY-MM-DD" format */
  date: string;
  /** Total step count for that day */
  value: number;
}

export interface ExerciseEntry {
  /** ISO datetime string */
  startTime: string;
  /** ISO datetime string */
  endTime: string;
  /** Samsung Health exercise type (e.g. "WALKING", "RUNNING") */
  type: string;
  /** Distance in meters */
  distance: string;
  /** Duration in milliseconds */
  duration: string;
}

export interface ConnectionStatus {
  steps: boolean;
  exercise: boolean;
  connected: boolean;
}
