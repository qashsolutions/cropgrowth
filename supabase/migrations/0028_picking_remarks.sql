-- The officer can add a remark to a picking (field H06). Optional, up to 500 letters, like other free text.
alter table pickings add column remarks text check (remarks is null or length(remarks) <= 500);
