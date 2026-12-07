-- The Founders offer is withdrawn from the website. Its help question is hidden, not deleted.
update faqs set published = false, updated_at = now() where question = 'What is the Founders plan?';
