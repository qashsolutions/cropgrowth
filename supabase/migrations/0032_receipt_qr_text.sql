-- R19, server side: the text inside a receipt's QR code. The website asks for it; it never works a rule out itself (hard rule 6).
create function receipt_qr(p_no text, p_code text, p_link text) returns text language sql immutable as $$
  select case when coalesce(btrim(p_link), '') = '' then 'CROPGROWTH RECEIPT ' || p_no || ' CODE ' || p_code
              else rtrim(btrim(p_link), '/') || '/check?r=' || p_no || '&c=' || p_code end
$$;
revoke execute on function receipt_qr(text, text, text) from public, anon;
grant execute on function receipt_qr(text, text, text) to authenticated;
