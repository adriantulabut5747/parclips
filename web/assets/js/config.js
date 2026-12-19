/* parclips settings.
   Leave supabaseUrl and supabaseAnonKey empty to run in local mode: the web app then keeps clips
   in this browser only, which is handy for trying it out.
   To sync with the Android keyboard, create a Supabase project, run supabase/schema.sql in it,
   and paste the project's URL and its public "anon" key below. The anon key is meant to be public;
   never put the "service_role" key here. See docs/SETUP.md. */
window.PARCLIPS_CONFIG = {
  supabaseUrl: "https://hylfteiecsafkoqoyrjr.supabase.co",
  supabaseAnonKey: "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Imh5bGZ0ZWllY3NhZmtvcW95cmpyIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTc2NzIwMjEsImV4cCI6MjExMzI0ODAyMX0.nmYCRBZSDcsTopNn_5tc7GTVrvlOQ_GUiYFUujIpIP8",
  // Link to the Android install file (APK) once it's hosted, e.g. a GitHub release asset.
  androidApkUrl: ""
};
