-- ============================================================================
-- AI Doctor — Complete Supabase PostgreSQL Schema, RLS Policies & Helper Queries
-- Paste and run this entire script in the Supabase Dashboard -> SQL Editor.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- 1. Helper: Updated-At Trigger Function
CREATE OR REPLACE FUNCTION public.set_updated_at()
RETURNS trigger
LANGUAGE plpgsql
SET search_path = public
AS $$
BEGIN
  NEW.updated_at = now();
  RETURN NEW;
END;
$$;

-- 2. Helper: Super Admin Verification (matches verified email on auth.users)
CREATE OR REPLACE FUNCTION public.is_admin()
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public, auth
AS $$
  SELECT EXISTS (
    SELECT 1
    FROM auth.users u
    WHERE u.id = auth.uid()
      AND lower(u.email) = 'emmanuelsansah020@gmail.com'
      AND u.email_confirmed_at IS NOT NULL
  );
$$;

-- ============================================================================
-- TABLES
-- ============================================================================

-- Users (Patients & Doctors)
CREATE TABLE IF NOT EXISTS public.users (
  user_id text PRIMARY KEY DEFAULT (auth.uid())::text,
  name text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 80),
  email text NOT NULL CHECK (char_length(email) BETWEEN 3 AND 160),
  role text NOT NULL DEFAULT 'patient' CHECK (role IN ('patient', 'doctor')),
  country_code text DEFAULT 'GH' CHECK (country_code IS NULL OR char_length(country_code) BETWEEN 1 AND 12),
  premium_active boolean NOT NULL DEFAULT false,
  premium_expires_at text CHECK (premium_expires_at IS NULL OR char_length(premium_expires_at) <= 40),
  specialty text CHECK (specialty IS NULL OR char_length(specialty) <= 80),
  qualifications text CHECK (qualifications IS NULL OR char_length(qualifications) <= 160),
  reg_number text CHECK (reg_number IS NULL OR char_length(reg_number) <= 64),
  contact_number text CHECK (contact_number IS NULL OR char_length(contact_number) <= 40),
  bio text CHECK (bio IS NULL OR char_length(bio) <= 500),
  allergies text[] NOT NULL DEFAULT '{}'::text[],
  existing_conditions text[] NOT NULL DEFAULT '{}'::text[],
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

-- Verified & Pending Doctors Directory
CREATE TABLE IF NOT EXISTS public.doctors (
  doctor_id text PRIMARY KEY,
  full_name text NOT NULL CHECK (char_length(full_name) BETWEEN 2 AND 80),
  specialty text NOT NULL CHECK (char_length(specialty) BETWEEN 2 AND 80),
  qualifications text NOT NULL CHECK (char_length(qualifications) BETWEEN 2 AND 160),
  reg_number text CHECK (reg_number IS NULL OR char_length(reg_number) <= 64),
  contact_number text NOT NULL CHECK (char_length(contact_number) BETWEEN 4 AND 40),
  bio text CHECK (bio IS NULL OR char_length(bio) <= 500),
  availability text CHECK (availability IS NULL OR char_length(availability) <= 120),
  verification_status text NOT NULL DEFAULT 'pending' CHECK (verification_status IN ('pending', 'verified', 'rejected')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

-- Medications Schedule
CREATE TABLE IF NOT EXISTS public.medications (
  id text PRIMARY KEY DEFAULT (gen_random_uuid())::text,
  user_id text NOT NULL DEFAULT (auth.uid())::text REFERENCES public.users(user_id) ON DELETE CASCADE,
  name text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 100),
  dosage text NOT NULL CHECK (char_length(dosage) BETWEEN 1 AND 60),
  schedule_time text NOT NULL CHECK (char_length(schedule_time) BETWEEN 1 AND 40),
  frequency text NOT NULL CHECK (char_length(frequency) BETWEEN 1 AND 60),
  active boolean NOT NULL DEFAULT true,
  taken_today boolean NOT NULL DEFAULT false,
  last_taken_date text CHECK (last_taken_date IS NULL OR char_length(last_taken_date) <= 20),
  notes text CHECK (notes IS NULL OR char_length(notes) <= 250),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

-- Patient Vitals Log
CREATE TABLE IF NOT EXISTS public.vitals (
  id text PRIMARY KEY DEFAULT (gen_random_uuid())::text,
  user_id text NOT NULL DEFAULT (auth.uid())::text REFERENCES public.users(user_id) ON DELETE CASCADE,
  type text NOT NULL CHECK (type IN ('Blood Pressure', 'Blood Glucose', 'Body Temperature', 'Heart Rate', 'SpO2', 'Weight')),
  value text NOT NULL CHECK (char_length(value) BETWEEN 1 AND 30),
  unit text NOT NULL CHECK (char_length(unit) BETWEEN 1 AND 20),
  status text NOT NULL DEFAULT 'Normal' CHECK (status IN ('Normal', 'Watch', 'High')),
  notes text CHECK (notes IS NULL OR char_length(notes) <= 250),
  recorded_at_label text NOT NULL CHECK (char_length(recorded_at_label) BETWEEN 1 AND 40),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

-- AI-Explained Medical Reports
CREATE TABLE IF NOT EXISTS public.reports (
  id text PRIMARY KEY DEFAULT (gen_random_uuid())::text,
  user_id text NOT NULL DEFAULT (auth.uid())::text REFERENCES public.users(user_id) ON DELETE CASCADE,
  title text NOT NULL CHECK (char_length(title) BETWEEN 1 AND 120),
  report_date text NOT NULL CHECK (char_length(report_date) BETWEEN 1 AND 40),
  source_type text NOT NULL CHECK (source_type IN ('image', 'pdf', 'text')),
  summary text NOT NULL CHECK (char_length(summary) BETWEEN 1 AND 2000),
  key_findings text[] NOT NULL DEFAULT '{}'::text[],
  abnormal_findings text[] NOT NULL DEFAULT '{}'::text[],
  questions_for_doctor text[] NOT NULL DEFAULT '{}'::text[],
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

-- Payment Receipts & Doctor Access Pass Transactions
CREATE TABLE IF NOT EXISTS public.transactions (
  id text PRIMARY KEY DEFAULT (gen_random_uuid())::text,
  user_id text NOT NULL DEFAULT (auth.uid())::text REFERENCES public.users(user_id) ON DELETE CASCADE,
  reference text NOT NULL UNIQUE CHECK (char_length(reference) BETWEEN 4 AND 64),
  amount_minor bigint NOT NULL CHECK (amount_minor > 0),
  currency text NOT NULL DEFAULT 'GHS' CHECK (char_length(currency) BETWEEN 1 AND 10),
  plan_name text NOT NULL CHECK (char_length(plan_name) BETWEEN 1 AND 80),
  payment_method text NOT NULL CHECK (char_length(payment_method) BETWEEN 1 AND 40),
  status text NOT NULL DEFAULT 'success' CHECK (status IN ('success', 'failed')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

-- Consent-Based Care Requests
CREATE TABLE IF NOT EXISTS public.care_requests (
  id text PRIMARY KEY DEFAULT (gen_random_uuid())::text,
  patient_id text NOT NULL REFERENCES public.users(user_id) ON DELETE CASCADE,
  patient_name text NOT NULL CHECK (char_length(patient_name) BETWEEN 1 AND 80),
  patient_email text NOT NULL CHECK (char_length(patient_email) BETWEEN 3 AND 160),
  doctor_id text NOT NULL REFERENCES public.doctors(doctor_id) ON DELETE CASCADE,
  doctor_name text NOT NULL CHECK (char_length(doctor_name) BETWEEN 1 AND 80),
  specialty text NOT NULL CHECK (char_length(specialty) BETWEEN 1 AND 80),
  contact_number text NOT NULL CHECK (char_length(contact_number) BETWEEN 1 AND 40),
  message text NOT NULL CHECK (char_length(message) BETWEEN 1 AND 1000),
  share_health_profile boolean NOT NULL DEFAULT false,
  status text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'replied', 'connected', 'declined')),
  doctor_reply text CHECK (doctor_reply IS NULL OR char_length(doctor_reply) <= 1000),
  replied_at_label text CHECK (replied_at_label IS NULL OR char_length(replied_at_label) <= 40),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

-- Doctor Appointments
CREATE TABLE IF NOT EXISTS public.appointments (
  id text PRIMARY KEY DEFAULT (gen_random_uuid())::text,
  patient_id text NOT NULL REFERENCES public.users(user_id) ON DELETE CASCADE,
  patient_name text NOT NULL CHECK (char_length(patient_name) BETWEEN 1 AND 80),
  doctor_id text NOT NULL REFERENCES public.doctors(doctor_id) ON DELETE CASCADE,
  doctor_name text NOT NULL CHECK (char_length(doctor_name) BETWEEN 1 AND 80),
  specialty text NOT NULL CHECK (char_length(specialty) BETWEEN 1 AND 80),
  date text NOT NULL CHECK (char_length(date) BETWEEN 1 AND 30),
  time text NOT NULL CHECK (char_length(time) BETWEEN 1 AND 30),
  reason text NOT NULL CHECK (char_length(reason) BETWEEN 1 AND 500),
  consultation_type text NOT NULL DEFAULT 'In-Person' CHECK (consultation_type IN ('In-Person', 'Video / Phone')),
  status text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'approved', 'rejected', 'cancelled', 'completed')),
  doctor_notes text CHECK (doctor_notes IS NULL OR char_length(doctor_notes) <= 500),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

-- Private Doctor-Patient Conversations
CREATE TABLE IF NOT EXISTS public.conversations (
  id text PRIMARY KEY,
  patient_id text NOT NULL REFERENCES public.users(user_id) ON DELETE CASCADE,
  patient_name text NOT NULL CHECK (char_length(patient_name) BETWEEN 1 AND 80),
  doctor_id text NOT NULL REFERENCES public.doctors(doctor_id) ON DELETE CASCADE,
  doctor_name text NOT NULL CHECK (char_length(doctor_name) BETWEEN 1 AND 80),
  specialty text NOT NULL CHECK (char_length(specialty) BETWEEN 1 AND 80),
  doctor_phone text CHECK (doctor_phone IS NULL OR char_length(doctor_phone) <= 40),
  member_uids text[] NOT NULL CHECK (array_length(member_uids, 1) = 2),
  last_message text NOT NULL DEFAULT '' CHECK (char_length(last_message) <= 1000),
  last_message_at_label text NOT NULL DEFAULT '' CHECK (char_length(last_message_at_label) <= 40),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

-- Individual Messages inside a Conversation
CREATE TABLE IF NOT EXISTS public.chat_messages (
  id text PRIMARY KEY DEFAULT (gen_random_uuid())::text,
  conversation_id text NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
  sender_id text NOT NULL DEFAULT (auth.uid())::text,
  sender_name text NOT NULL CHECK (char_length(sender_name) BETWEEN 1 AND 80),
  member_uids text[] NOT NULL CHECK (array_length(member_uids, 1) = 2),
  text text NOT NULL CHECK (char_length(text) BETWEEN 1 AND 2000),
  sent_at_label text NOT NULL CHECK (char_length(sent_at_label) BETWEEN 1 AND 40),
  created_at timestamptz NOT NULL DEFAULT now()
);

-- Consented Shared Health Profiles (Patient -> Specific Doctor)
CREATE TABLE IF NOT EXISTS public.shared_profiles (
  id text PRIMARY KEY,
  patient_id text NOT NULL REFERENCES public.users(user_id) ON DELETE CASCADE,
  patient_name text NOT NULL CHECK (char_length(patient_name) BETWEEN 1 AND 80),
  doctor_id text NOT NULL REFERENCES public.doctors(doctor_id) ON DELETE CASCADE,
  member_uids text[] NOT NULL CHECK (array_length(member_uids, 1) = 2),
  allergies text[] NOT NULL DEFAULT '{}'::text[],
  existing_conditions text[] NOT NULL DEFAULT '{}'::text[],
  vitals_summary text NOT NULL DEFAULT '' CHECK (char_length(vitals_summary) <= 1000),
  medications_summary text NOT NULL DEFAULT '' CHECK (char_length(medications_summary) <= 1000),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

-- ============================================================================
-- INDEXES
-- ============================================================================
CREATE INDEX IF NOT EXISTS idx_doctors_status ON public.doctors (verification_status);
CREATE INDEX IF NOT EXISTS idx_meds_user ON public.medications (user_id);
CREATE INDEX IF NOT EXISTS idx_vitals_user ON public.vitals (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_reports_user ON public.reports (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_tx_user ON public.transactions (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_care_req_patient ON public.care_requests (patient_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_care_req_doctor ON public.care_requests (doctor_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_appt_patient ON public.appointments (patient_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_appt_doctor ON public.appointments (doctor_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_conv_members ON public.conversations USING GIN (member_uids);
CREATE INDEX IF NOT EXISTS idx_msg_conv ON public.chat_messages (conversation_id, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_shared_members ON public.shared_profiles USING GIN (member_uids);

-- ============================================================================
-- UPDATED_AT TRIGGERS
-- ============================================================================
DROP TRIGGER IF EXISTS trg_users_updated_at ON public.users;
CREATE TRIGGER trg_users_updated_at BEFORE UPDATE ON public.users FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

DROP TRIGGER IF EXISTS trg_doctors_updated_at ON public.doctors;
CREATE TRIGGER trg_doctors_updated_at BEFORE UPDATE ON public.doctors FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

DROP TRIGGER IF EXISTS trg_medications_updated_at ON public.medications;
CREATE TRIGGER trg_medications_updated_at BEFORE UPDATE ON public.medications FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

DROP TRIGGER IF EXISTS trg_vitals_updated_at ON public.vitals;
CREATE TRIGGER trg_vitals_updated_at BEFORE UPDATE ON public.vitals FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

DROP TRIGGER IF EXISTS trg_reports_updated_at ON public.reports;
CREATE TRIGGER trg_reports_updated_at BEFORE UPDATE ON public.reports FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

DROP TRIGGER IF EXISTS trg_transactions_updated_at ON public.transactions;
CREATE TRIGGER trg_transactions_updated_at BEFORE UPDATE ON public.transactions FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

DROP TRIGGER IF EXISTS trg_care_requests_updated_at ON public.care_requests;
CREATE TRIGGER trg_care_requests_updated_at BEFORE UPDATE ON public.care_requests FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

DROP TRIGGER IF EXISTS trg_appointments_updated_at ON public.appointments;
CREATE TRIGGER trg_appointments_updated_at BEFORE UPDATE ON public.appointments FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

DROP TRIGGER IF EXISTS trg_conversations_updated_at ON public.conversations;
CREATE TRIGGER trg_conversations_updated_at BEFORE UPDATE ON public.conversations FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

DROP TRIGGER IF EXISTS trg_shared_profiles_updated_at ON public.shared_profiles;
CREATE TRIGGER trg_shared_profiles_updated_at BEFORE UPDATE ON public.shared_profiles FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

-- ============================================================================
-- ROW LEVEL SECURITY (RLS) POLICIES
-- ============================================================================
ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.doctors ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.medications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vitals ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.transactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.care_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.appointments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.chat_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.shared_profiles ENABLE ROW LEVEL SECURITY;

-- USERS
DROP POLICY IF EXISTS users_select ON public.users;
CREATE POLICY users_select ON public.users FOR SELECT
  USING (user_id = (auth.uid())::text OR public.is_admin());

DROP POLICY IF EXISTS users_insert ON public.users;
CREATE POLICY users_insert ON public.users FOR INSERT
  WITH CHECK (user_id = (auth.uid())::text AND premium_active = false);

DROP POLICY IF EXISTS users_update ON public.users;
CREATE POLICY users_update ON public.users FOR UPDATE
  USING (user_id = (auth.uid())::text OR public.is_admin())
  WITH CHECK (user_id = (auth.uid())::text OR public.is_admin());

-- DOCTORS
DROP POLICY IF EXISTS doctors_select ON public.doctors;
CREATE POLICY doctors_select ON public.doctors FOR SELECT
  USING (
    auth.uid() IS NOT NULL AND (
      verification_status = 'verified' OR
      doctor_id = (auth.uid())::text OR
      public.is_admin()
    )
  );

DROP POLICY IF EXISTS doctors_insert ON public.doctors;
CREATE POLICY doctors_insert ON public.doctors FOR INSERT
  WITH CHECK (
    public.is_admin() OR (
      doctor_id = (auth.uid())::text AND verification_status = 'pending'
    )
  );

DROP POLICY IF EXISTS doctors_update ON public.doctors;
CREATE POLICY doctors_update ON public.doctors FOR UPDATE
  USING (doctor_id = (auth.uid())::text OR public.is_admin())
  WITH CHECK (
    public.is_admin() OR (
      doctor_id = (auth.uid())::text AND
      verification_status = (SELECT d.verification_status FROM public.doctors d WHERE d.doctor_id = (auth.uid())::text)
    )
  );

-- MEDICATIONS
DROP POLICY IF EXISTS medications_all_owner ON public.medications;
CREATE POLICY medications_all_owner ON public.medications FOR ALL
  USING (user_id = (auth.uid())::text)
  WITH CHECK (user_id = (auth.uid())::text);

-- VITALS
DROP POLICY IF EXISTS vitals_all_owner ON public.vitals;
CREATE POLICY vitals_all_owner ON public.vitals FOR ALL
  USING (user_id = (auth.uid())::text)
  WITH CHECK (user_id = (auth.uid())::text);

-- REPORTS
DROP POLICY IF EXISTS reports_owner_select ON public.reports;
CREATE POLICY reports_owner_select ON public.reports FOR SELECT
  USING (user_id = (auth.uid())::text);

DROP POLICY IF EXISTS reports_owner_insert ON public.reports;
CREATE POLICY reports_owner_insert ON public.reports FOR INSERT
  WITH CHECK (user_id = (auth.uid())::text);

DROP POLICY IF EXISTS reports_owner_delete ON public.reports;
CREATE POLICY reports_owner_delete ON public.reports FOR DELETE
  USING (user_id = (auth.uid())::text);

-- TRANSACTIONS
DROP POLICY IF EXISTS transactions_select ON public.transactions;
CREATE POLICY transactions_select ON public.transactions FOR SELECT
  USING (user_id = (auth.uid())::text OR public.is_admin());

DROP POLICY IF EXISTS transactions_insert ON public.transactions;
CREATE POLICY transactions_insert ON public.transactions FOR INSERT
  WITH CHECK (user_id = (auth.uid())::text);

-- CARE REQUESTS
DROP POLICY IF EXISTS care_requests_select ON public.care_requests;
CREATE POLICY care_requests_select ON public.care_requests FOR SELECT
  USING (patient_id = (auth.uid())::text OR doctor_id = (auth.uid())::text OR public.is_admin());

DROP POLICY IF EXISTS care_requests_insert ON public.care_requests;
CREATE POLICY care_requests_insert ON public.care_requests FOR INSERT
  WITH CHECK (patient_id = (auth.uid())::text AND status = 'pending');

DROP POLICY IF EXISTS care_requests_update ON public.care_requests;
CREATE POLICY care_requests_update ON public.care_requests FOR UPDATE
  USING (patient_id = (auth.uid())::text OR doctor_id = (auth.uid())::text OR public.is_admin())
  WITH CHECK (patient_id = (auth.uid())::text OR doctor_id = (auth.uid())::text OR public.is_admin());

-- APPOINTMENTS
DROP POLICY IF EXISTS appointments_select ON public.appointments;
CREATE POLICY appointments_select ON public.appointments FOR SELECT
  USING (patient_id = (auth.uid())::text OR doctor_id = (auth.uid())::text OR public.is_admin());

DROP POLICY IF EXISTS appointments_insert ON public.appointments;
CREATE POLICY appointments_insert ON public.appointments FOR INSERT
  WITH CHECK (patient_id = (auth.uid())::text AND status = 'pending');

DROP POLICY IF EXISTS appointments_update ON public.appointments;
CREATE POLICY appointments_update ON public.appointments FOR UPDATE
  USING (patient_id = (auth.uid())::text OR doctor_id = (auth.uid())::text OR public.is_admin())
  WITH CHECK (patient_id = (auth.uid())::text OR doctor_id = (auth.uid())::text OR public.is_admin());

-- CONVERSATIONS
DROP POLICY IF EXISTS conversations_select ON public.conversations;
CREATE POLICY conversations_select ON public.conversations FOR SELECT
  USING ((auth.uid())::text = ANY(member_uids) OR public.is_admin());

DROP POLICY IF EXISTS conversations_insert ON public.conversations;
CREATE POLICY conversations_insert ON public.conversations FOR INSERT
  WITH CHECK ((auth.uid())::text = ANY(member_uids));

DROP POLICY IF EXISTS conversations_update ON public.conversations;
CREATE POLICY conversations_update ON public.conversations FOR UPDATE
  USING ((auth.uid())::text = ANY(member_uids) OR public.is_admin())
  WITH CHECK ((auth.uid())::text = ANY(member_uids) OR public.is_admin());

-- CHAT MESSAGES
DROP POLICY IF EXISTS chat_messages_select ON public.chat_messages;
CREATE POLICY chat_messages_select ON public.chat_messages FOR SELECT
  USING ((auth.uid())::text = ANY(member_uids) OR public.is_admin());

DROP POLICY IF EXISTS chat_messages_insert ON public.chat_messages;
CREATE POLICY chat_messages_insert ON public.chat_messages FOR INSERT
  WITH CHECK (
    sender_id = (auth.uid())::text AND
    (auth.uid())::text = ANY(member_uids)
  );

-- SHARED PROFILES
DROP POLICY IF EXISTS shared_profiles_select ON public.shared_profiles;
CREATE POLICY shared_profiles_select ON public.shared_profiles FOR SELECT
  USING ((auth.uid())::text = ANY(member_uids) OR public.is_admin());

DROP POLICY IF EXISTS shared_profiles_insert ON public.shared_profiles;
CREATE POLICY shared_profiles_insert ON public.shared_profiles FOR INSERT
  WITH CHECK (patient_id = (auth.uid())::text);

DROP POLICY IF EXISTS shared_profiles_update ON public.shared_profiles;
CREATE POLICY shared_profiles_update ON public.shared_profiles FOR UPDATE
  USING (patient_id = (auth.uid())::text)
  WITH CHECK (patient_id = (auth.uid())::text);

DROP POLICY IF EXISTS shared_profiles_delete ON public.shared_profiles;
CREATE POLICY shared_profiles_delete ON public.shared_profiles FOR DELETE
  USING (patient_id = (auth.uid())::text OR public.is_admin());

-- ============================================================================
-- EXPLICIT ROLE GRANTS (Required when tables are created via SQL Editor)
-- ============================================================================
GRANT USAGE ON SCHEMA public TO authenticated;
REVOKE ALL ON ALL TABLES IN SCHEMA public FROM anon;

GRANT SELECT, INSERT, UPDATE ON public.users TO authenticated;
GRANT SELECT, INSERT, UPDATE ON public.doctors TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.medications TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.vitals TO authenticated;
GRANT SELECT, INSERT, DELETE ON public.reports TO authenticated;
GRANT SELECT, INSERT ON public.transactions TO authenticated;
GRANT SELECT, INSERT, UPDATE ON public.care_requests TO authenticated;
GRANT SELECT, INSERT, UPDATE ON public.appointments TO authenticated;
GRANT SELECT, INSERT, UPDATE ON public.conversations TO authenticated;
GRANT SELECT, INSERT ON public.chat_messages TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.shared_profiles TO authenticated;
GRANT EXECUTE ON FUNCTION public.is_admin() TO authenticated;

-- ============================================================================
-- SEED VERIFIED GHANA DOCTORS
-- ============================================================================
INSERT INTO public.doctors (
  doctor_id, full_name, specialty, qualifications, reg_number, contact_number, bio, availability, verification_status
) VALUES
  (
    'sample_dr_mensah',
    'Dr. Kwame Mensah',
    'General Practitioner',
    'MBChB, University of Ghana Medical School',
    'MDC-GH-10482',
    '+233 24 123 4567',
    'General practitioner with 12 years of community primary care experience in Accra.',
    'Mon–Fri · 8:00 AM – 4:00 PM',
    'verified'
  ),
  (
    'sample_dr_owusu',
    'Dr. Akosua Owusu',
    'Pediatrician',
    'MD, FWACP (Paediatrics)',
    'MDC-GH-11904',
    '+233 20 987 6543',
    'Pediatrician focusing on child nutrition, immunizations, and preventive family guidance.',
    'Mon–Sat · 9:00 AM – 3:00 PM',
    'verified'
  ),
  (
    'sample_dr_annan',
    'Dr. Kofi Boateng',
    'Cardiologist',
    'MBChB, MRCP (UK)',
    'MDC-GH-09321',
    '+233 27 555 0192',
    'Consultant cardiologist specializing in hypertension management and preventive heart wellness.',
    'Tue–Fri · 10:00 AM – 5:00 PM',
    'verified'
  )
ON CONFLICT (doctor_id) DO NOTHING;

-- ============================================================================
-- USEFUL ADMIN & ANALYTICS SQL QUERIES (RUN AD-HOC IN SUPABASE SQL EDITOR)
-- ============================================================================
-- 1) Approve a pending doctor:
--    UPDATE public.doctors SET verification_status = 'verified' WHERE doctor_id = '<DOCTOR_UUID>';
--
-- 2) List all verified doctors by specialty:
--    SELECT doctor_id, full_name, specialty, qualifications, availability
--    FROM public.doctors WHERE verification_status = 'verified' ORDER BY full_name;
--
-- 3) View upcoming approved or pending appointments for a doctor:
--    SELECT id, patient_name, date, time, consultation_type, status, reason
--    FROM public.appointments
--    WHERE doctor_id = '<DOCTOR_UUID>' AND status IN ('pending', 'approved')
--    ORDER BY date ASC, time ASC;
--
-- 4) Patient medication adherence rate today:
--    SELECT user_id,
--           COUNT(*) AS total_meds,
--           COUNT(*) FILTER (WHERE taken_today) AS taken_today,
--           ROUND(100.0 * COUNT(*) FILTER (WHERE taken_today) / NULLIF(COUNT(*), 0), 1) AS adherence_pct
--    FROM public.medications
--    GROUP BY user_id;
